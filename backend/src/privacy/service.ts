import type { Pool } from "pg";
import { verifyPassword } from "../auth/password.js";
import type { AuthOperations } from "../auth/types.js";
import type { VoiceStore } from "../voice/store.js";
import type { ReportPhotoStore } from "../reports/photo-store.js";
import {
  type PrivacyConsent,
  type PrivacyOperations,
  CURRENT_PRIVACY_VERSION,
  OutdatedConsentVersionError,
  WrongPasswordError
} from "./types.js";

export class PrivacyService implements PrivacyOperations {
  constructor(
    private readonly pool: Pool,
    private readonly auth: Pick<AuthOperations, "getProfile">,
    private readonly voiceStore?: Pick<VoiceStore, "remove">,
    private readonly photoStore?: Pick<ReportPhotoStore, "remove">
  ) {}

  async getConsent(accessToken: string): Promise<PrivacyConsent> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<{ version: number | null; consented_at: Date | null }>(
      "SELECT privacy_consent_version AS version, privacy_consent_at AS consented_at FROM users WHERE id = $1",
      [user.id]
    );
    const row = result.rows[0];
    return {
      version: row?.version ?? null,
      consentedAt: row?.consented_at?.toISOString() ?? null,
      currentVersion: CURRENT_PRIVACY_VERSION
    };
  }

  async recordConsent(accessToken: string, version: number): Promise<PrivacyConsent> {
    if (version !== CURRENT_PRIVACY_VERSION) throw new OutdatedConsentVersionError("Outdated privacy version");
    const user = await this.auth.getProfile(accessToken);
    await this.pool.query(
      "UPDATE users SET privacy_consent_version = $2, privacy_consent_at = now(), updated_at = now() WHERE id = $1",
      [user.id, version]
    );
    return this.getConsent(accessToken);
  }

  async exportData(accessToken: string): Promise<Record<string, unknown>> {
    const user = await this.auth.getProfile(accessToken);
    const query = async (sql: string) => (await this.pool.query(sql, [user.id])).rows;

    const [account] = await query(
      `SELECT u.email, u.created_at, u.privacy_consent_version, u.privacy_consent_at,
              p.username, p.nickname, p.spoken_languages, p.visibility_enabled, p.nearby_radius_meters, p.chat_requests_enabled,
              p.car, p.vehicle_type, p.plate_district, p.status_text, p.profile_image IS NOT NULL AS has_profile_image
       FROM users u JOIN profiles p ON p.user_id = u.id WHERE u.id = $1`
    );
    return {
      exportedAt: new Date().toISOString(),
      account,
      currentLocation: (await query(
        `SELECT ST_Y(position::geometry) AS latitude, ST_X(position::geometry) AS longitude,
                accuracy_meters, speed_meters_per_second, bearing_degrees, motion_state, updated_at
         FROM current_driver_locations WHERE user_id = $1`
      ))[0] ?? null,
      messageRequests: await query(
        `SELECT CASE WHEN r.sender_user_id = $1 THEN 'sent' ELSE 'received' END AS direction,
                other.username AS other_user, r.status, r.created_at, r.responded_at
         FROM message_requests r
         JOIN profiles other ON other.user_id =
           CASE WHEN r.sender_user_id = $1 THEN r.recipient_user_id ELSE r.sender_user_id END
         WHERE $1 IN (r.sender_user_id, r.recipient_user_id)
         ORDER BY r.created_at`
      ),
      chatMessages: await query(
        `SELECT other.username AS chat_partner, m.sender_user_id = $1 AS sent_by_me,
                m.kind, m.body, m.voice_duration_ms, m.created_at
         FROM messages m
         JOIN conversations c ON c.id = m.conversation_id
         JOIN profiles other ON other.user_id =
           CASE WHEN c.user_low_id = $1 THEN c.user_high_id ELSE c.user_low_id END
         WHERE $1 IN (c.user_low_id, c.user_high_id)
         ORDER BY m.created_at`
      ),
      games: await query(
        `SELECT g.game_type, g.status, g.winner_user_id = $1 AS won, g.created_at
         FROM games g WHERE $1 IN (g.inviter_user_id, g.invitee_user_id) ORDER BY g.created_at`
      ),
      jamGroups: await query(
        `SELECT g.name, m.automatic, m.joined_at, m.left_at
         FROM jam_group_members m JOIN jam_groups g ON g.id = m.group_id
         WHERE m.user_id = $1 ORDER BY m.joined_at`
      ),
      jamGroupMessages: await query(
        `SELECT g.name AS group_name, m.kind, m.body, m.voice_duration_ms, m.created_at
         FROM jam_group_messages m JOIN jam_groups g ON g.id = m.group_id
         WHERE m.sender_user_id = $1 ORDER BY m.created_at`
      ),
      trafficReports: await query(
        `SELECT type, text, photo_file IS NOT NULL AS has_photo,
                ST_Y(position::geometry) AS latitude, ST_X(position::geometry) AS longitude,
                created_at, expires_at
         FROM traffic_reports WHERE reporter_user_id = $1 ORDER BY created_at`
      ),
      trafficReportVotes: await query(
        `SELECT r.type AS report_type, v.vote, v.created_at
         FROM traffic_report_votes v JOIN traffic_reports r ON r.id = v.report_id
         WHERE v.user_id = $1 ORDER BY v.created_at`
      ),
      reportPoints: await query(
        "SELECT report_type, created_at FROM report_points WHERE reporter_user_id = $1 ORDER BY created_at"
      ),
      savedRoutes: await query(
        `SELECT name, ST_Y(start_point::geometry) AS start_latitude, ST_X(start_point::geometry) AS start_longitude,
                ST_Y(end_point::geometry) AS end_latitude, ST_X(end_point::geometry) AS end_longitude,
                days, from_minute, to_minute, time_zone, created_at
         FROM user_routes WHERE user_id = $1 ORDER BY created_at`
      ),
      blockedUsers: await query(
        `SELECT p.username, b.created_at
         FROM user_blocks b JOIN profiles p ON p.user_id = b.blocked_user_id
         WHERE b.blocker_user_id = $1 ORDER BY b.created_at`
      ),
      reportsFiled: await query(
        `SELECT p.username AS reported_user, r.reason, r.details, r.created_at
         FROM user_reports r JOIN profiles p ON p.user_id = r.reported_user_id
         WHERE r.reporter_user_id = $1 ORDER BY r.created_at`
      ),
      ratingsGiven: await query(
        `SELECT p.username AS rated_user, r.value, r.reason, r.comment, r.created_at, r.updated_at
         FROM driver_ratings r JOIN profiles p ON p.user_id = r.rated_user_id
         WHERE r.rater_user_id = $1 ORDER BY r.created_at`
      ),
      // Who rated stays hidden, as in the app.
      ratingsReceived: await query(
        "SELECT value, updated_at, disputed_at FROM driver_ratings WHERE rated_user_id = $1 ORDER BY updated_at"
      ),
      devices: await query(
        "SELECT platform, created_at, last_seen_at FROM device_push_tokens WHERE user_id = $1"
      )
    };
  }

  async deleteAccount(accessToken: string, password: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    const stored = await this.pool.query<{ password_hash: string }>(
      "SELECT password_hash FROM users WHERE id = $1",
      [user.id]
    );
    const hash = stored.rows[0]?.password_hash;
    if (!hash || !(await verifyPassword(password, hash))) throw new WrongPasswordError("Wrong password");

    // Files that disappear with the rows: voice messages in the user's chats and own group
    // messages, photos of own traffic reports. Removed right away instead of waiting for the
    // hourly cleanup jobs.
    const voiceFiles = await this.pool.query<{ file: string }>(
      `SELECT m.voice_file AS file FROM messages m JOIN conversations c ON c.id = m.conversation_id
       WHERE m.voice_file IS NOT NULL AND $1 IN (c.user_low_id, c.user_high_id)
       UNION
       SELECT voice_file FROM jam_group_messages WHERE voice_file IS NOT NULL AND sender_user_id = $1`,
      [user.id]
    );
    const photoFiles = await this.pool.query<{ file: string }>(
      "SELECT photo_file AS file FROM traffic_reports WHERE photo_file IS NOT NULL AND reporter_user_id = $1",
      [user.id]
    );

    // Every table references users with ON DELETE CASCADE: profile, sessions, location, requests,
    // chats (for both participants), games, group memberships and messages, reports, votes, blocks.
    await this.pool.query("DELETE FROM users WHERE id = $1", [user.id]);

    await removeQuietly(voiceFiles.rows.map((row) => row.file), this.voiceStore);
    await removeQuietly(photoFiles.rows.map((row) => row.file), this.photoStore);
  }
}

async function removeQuietly(files: string[], store?: { remove(file: string): Promise<void> }): Promise<void> {
  if (!store) return;
  for (const file of files) {
    try {
      await store.remove(file);
    } catch (error) {
      // The cleanup jobs remove leftover files later.
      console.error("Could not remove file of deleted account", error);
    }
  }
}
