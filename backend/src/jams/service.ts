import type { Pool, PoolClient } from "pg";
import { resolveBets } from "./bets.js";
import { CLEARING_RESET_AFTER, isJamClearing } from "./clearing.js";
import { isReportInviteCandidate, REPORT_GROUP_INTERVAL, REPORT_INVITE_RADIUS_METERS } from "./report-groups.js";
import { normalizeSlfAnswers, pickSlfLetter, scoreSlf, SLF_ROUND_SECONDS, type SlfAnswers } from "./slf.js";
import { estimateJam } from "./estimates.js";
import type { AuthOperations } from "../auth/types.js";
import { NotFoundError } from "../chat/types.js";
import type { JamInvitedEvent, RealtimeEventBus } from "../realtime/events.js";
import { VOICE_MESSAGE_LABEL, VoiceStore } from "../voice/store.js";
import { JAM_ACTIVE_SQL, jamGroupClosesAt, loadJamGroupCloseHours } from "./closing.js";
import { coarse, distanceMeters, findJamClusters, type JamCluster, type SlowDriver } from "./cluster.js";
import {
  type JamGroupSummary,
  type JamMembership,
  type JamMessage,
  type JamMessagePage,
  type JamOperations,
  NotJamMemberError,
  type JamBetsView,
  JamBetClosedError,
  JamSlfStateError,
  type SlfRoundView
} from "./types.js";

/** Drivers must be slow this long before they count for a jam. */
const SLOW_FOR = "3 minutes";
/** An invitation shows while the detection (every 30 seconds) still finds the driver in the jam. */
const INVITE_SEEN_WITHIN = "2 minutes";
/** Jams within this distance are listed (also used for "Nächster Stau in X km"). */
const LIST_RADIUS_METERS = 50_000;
const MATCH_DISTANCE_METERS = 1_500;
/** Reports this close to a jam (plus half its length) are posted in the jam group. */
const REPORT_NOTICE_DISTANCE_METERS = MATCH_DISTANCE_METERS;

// $1 is the reading user; `other` is the SQL expression of the other user.
function noBlockBetween(other: string): string {
  return `NOT EXISTS (
    SELECT 1 FROM user_blocks b
    WHERE (b.blocker_user_id = $1 AND b.blocked_user_id = ${other})
       OR (b.blocker_user_id = ${other} AND b.blocked_user_id = $1)
  )`;
}

interface StoredGroup {
  id: string;
  name: string;
  road: string | null;
  place_name: string | null;
}

interface GroupRow {
  id: string;
  name: string;
  center_latitude: number;
  center_longitude: number;
  path: Array<[number, number]>;
  member_count: number;
  length_meters: number;
  average_speed_kmh: number;
  lanes: number | null;
  road: string | null;
  place_name: string | null;
  trend_length_meters: number | null;
  started_at: Date;
  below_threshold_since: Date | null;
  distance_meters: number | null;
  membership: JamMembership;
  unread_count: number;
  active_members: number;
  invited: boolean;
  clearing_since: Date | null;
  bearing_degrees: number | null;
  members: Array<{ id: string; username: string }> | null;
}

interface MessageRow {
  id: string;
  group_id: string;
  sender_user_id: string;
  sender_username: string;
  body: string;
  kind: "text" | "system" | "voice";
  voice_duration_ms: number | null;
  system_code: string | null;
  system_args: Record<string, string> | null;
  created_at: Date;
  sender_distance_meters: number | null;
}

const GROUP_SELECT = `
  SELECT g.id, g.name,
         ST_Y(g.center::geometry)::float8 AS center_latitude,
         ST_X(g.center::geometry)::float8 AS center_longitude,
         g.path, g.member_count, g.length_meters, g.average_speed_kmh::float8 AS average_speed_kmh, g.lanes, g.road, g.place_name, g.trend_length_meters, g.started_at, g.below_threshold_since, g.clearing_since, g.bearing_degrees::float8 AS bearing_degrees,
         (round(ST_Distance(g.center, own.position) / 100) * 100)::int AS distance_meters,
         CASE WHEN me.user_id IS NULL THEN 'none' WHEN me.left_at IS NULL THEN 'member' ELSE 'left' END AS membership,
         (SELECT count(*)::int FROM jam_group_members active WHERE active.group_id = g.id AND active.left_at IS NULL) AS active_members,
         (me.user_id IS NULL AND ${JAM_ACTIVE_SQL} AND EXISTS (
           SELECT 1 FROM jam_group_invites invite
           WHERE invite.group_id = g.id AND invite.user_id = $1 AND invite.declined_at IS NULL
             AND invite.last_seen_at > now() - interval '${INVITE_SEEN_WITHIN}'
         )) AS invited,
         CASE WHEN me.user_id IS NULL OR me.left_at IS NOT NULL THEN 0 ELSE (
           SELECT count(*)::int FROM jam_group_messages unread
           WHERE unread.group_id = g.id AND unread.kind <> 'system' AND unread.sender_user_id <> $1
             AND unread.created_at > COALESCE(me.last_read_at, me.joined_at)
             AND ${noBlockBetween("unread.sender_user_id")}
         ) END AS unread_count,
         (SELECT json_agg(json_build_object('id', p.user_id, 'username', COALESCE(p.nickname, p.username)) ORDER BY m.joined_at)
          FROM jam_group_members m JOIN profiles p ON p.user_id = m.user_id
          WHERE m.group_id = g.id AND m.left_at IS NULL AND ${noBlockBetween("m.user_id")}) AS members
  FROM jam_groups g
  LEFT JOIN current_driver_locations own ON own.user_id = $1
  LEFT JOIN jam_group_members me ON me.group_id = g.id AND me.user_id = $1`;

export class JamService implements JamOperations {
  constructor(
    private readonly pool: Pool,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus,
    private readonly voiceStore: VoiceStore = new VoiceStore(),
    private readonly closeAfterHours: number = loadJamGroupCloseHours()
  ) {}

  async listJamGroups(accessToken: string): Promise<JamGroupSummary[]> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<GroupRow>(
      `${GROUP_SELECT}
       WHERE g.dissolved_at IS NULL
         AND ((own.position IS NOT NULL AND ST_DWithin(g.center, own.position, $2) AND ${JAM_ACTIVE_SQL})
              OR (me.user_id IS NOT NULL AND me.left_at IS NULL))
       ORDER BY ST_Distance(g.center, own.position) NULLS LAST
       LIMIT 20`,
      [user.id, LIST_RADIUS_METERS]
    );
    return result.rows.map((row) => toSummary(row, this.closeAfterHours));
  }

  async getJamGroup(accessToken: string, groupId: string): Promise<JamGroupSummary> {
    const user = await this.auth.getProfile(accessToken);
    return this.findGroup(user.id, groupId);
  }

  async joinJamGroup(accessToken: string, groupId: string): Promise<JamGroupSummary> {
    const user = await this.auth.getProfile(accessToken);
    const group = await this.findGroup(user.id, groupId);
    if (group.membership !== "member") {
      await this.pool.query(
        `INSERT INTO jam_group_members (group_id, user_id, automatic) VALUES ($1, $2, false)
         ON CONFLICT (group_id, user_id) DO UPDATE SET left_at = NULL, joined_at = now()`,
        [groupId, user.id]
      );
      await this.insertSystemMessage(this.pool, groupId, user.id, `${user.displayName} ist der Gruppe beigetreten.`, "jam_joined");
    }
    return this.findGroup(user.id, groupId);
  }

  async leaveJamGroup(accessToken: string, groupId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query(
      `UPDATE jam_group_members SET left_at = now()
       WHERE group_id = $1 AND user_id = $2 AND left_at IS NULL`,
      [groupId, user.id]
    );
    if (result.rowCount === 0) throw new NotJamMemberError("Not a member");
    await this.insertSystemMessage(this.pool, groupId, user.id, `${user.displayName} hat die Gruppe verlassen.`, "jam_left");
  }

  async reportClearing(accessToken: string, groupId: string): Promise<JamGroupSummary> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    const reported = await this.pool.query(
      "INSERT INTO jam_clearing_reports (group_id, user_id) VALUES ($1, $2) ON CONFLICT (group_id, user_id) DO NOTHING",
      [groupId, user.id]
    );
    if (reported.rowCount) {
      await this.pool.query("UPDATE jam_groups SET clearing_since = COALESCE(clearing_since, now()) WHERE id = $1", [groupId]);
      await this.insertMessage(this.pool, groupId, user.id, user.displayName, `${user.displayName} meldet: Es geht wieder.`, "system", undefined,
        { code: "jam_clearing_report", args: { name: user.displayName } });
    }
    return this.findGroup(user.id, groupId);
  }

  /** Marks jams whose known drivers got fast again and takes the mark back when nothing confirms it. */
  private async updateClearing(): Promise<void> {
    const drivers = await this.pool.query<{
      group_id: string; user_id: string; speed_kmh: number; clearing_since: Date | null;
    }>(
      `SELECT g.id AS group_id, l.user_id, (COALESCE(l.speed_meters_per_second, 0) * 3.6)::float8 AS speed_kmh, g.clearing_since
       FROM jam_groups g
       JOIN (
         SELECT group_id, user_id FROM jam_group_members WHERE left_at IS NULL
         UNION SELECT group_id, user_id FROM jam_group_invites
       ) known ON known.group_id = g.id
       JOIN current_driver_locations l ON l.user_id = known.user_id AND l.updated_at >= now() - interval '90 seconds'
       WHERE g.dissolved_at IS NULL AND ${JAM_ACTIVE_SQL}`
    );
    const clearing = new Set<string>();
    const byGroup = new Map<string, typeof drivers.rows>();
    for (const row of drivers.rows) byGroup.set(row.group_id, [...(byGroup.get(row.group_id) ?? []), row]);
    for (const [groupId, rows] of byGroup) {
      if (!isJamClearing(rows.map((row) => row.speed_kmh))) continue;
      clearing.add(groupId);
      if (rows[0]!.clearing_since) continue;
      await this.pool.query("UPDATE jam_groups SET clearing_since = now() WHERE id = $1", [groupId]);
      await this.insertMessage(this.pool, groupId, rows[0]!.user_id, "Traffic Jam", "Stau löst sich auf.", "system", undefined,
        { code: "jam_clearing", args: {} });
    }
    await this.pool.query(
      `WITH reset AS (
         UPDATE jam_groups g SET clearing_since = NULL
         WHERE g.clearing_since <= now() - interval '${CLEARING_RESET_AFTER}' AND NOT (g.id = ANY($1::uuid[]))
         RETURNING g.id
       )
       DELETE FROM jam_clearing_reports r USING reset WHERE r.group_id = reset.id`,
      [[...clearing]]
    );
  }

  async declineJamInvite(accessToken: string, groupId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    await this.pool.query(
      `INSERT INTO jam_group_invites (group_id, user_id, declined_at) VALUES ($1, $2, now())
       ON CONFLICT (group_id, user_id) DO UPDATE SET declined_at = now()`,
      [groupId, user.id]
    );
  }

  async getJamMessages(
    accessToken: string,
    groupId: string,
    options: { before?: string; limit: number }
  ): Promise<JamMessagePage> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    // Loading the newest page means the member has seen the chat.
    if (!options.before) await this.markRead(user.id, groupId);
    const result = await this.pool.query<MessageRow>(
      `SELECT m.id, m.group_id, m.sender_user_id, COALESCE(p.nickname, p.username) AS sender_username, m.body, m.kind, m.voice_duration_ms, m.system_code, m.system_args, m.created_at,
              (round(ST_Distance(own.position, sender.position) / 100) * 100)::int AS sender_distance_meters
       FROM jam_group_messages m
       JOIN profiles p ON p.user_id = m.sender_user_id
       LEFT JOIN current_driver_locations own ON own.user_id = $1
       LEFT JOIN current_driver_locations sender ON sender.user_id = m.sender_user_id AND m.sender_user_id <> $1
       WHERE m.group_id = $2
         AND ${noBlockBetween("m.sender_user_id")}
         AND ($3::uuid IS NULL OR (m.created_at, m.id) < (
           SELECT created_at, id FROM jam_group_messages WHERE id = $3 AND group_id = $2
         ))
       ORDER BY m.created_at DESC, m.id DESC
       LIMIT $4`,
      [user.id, groupId, options.before ?? null, options.limit + 1]
    );
    const hasMore = result.rows.length > options.limit;
    const page = result.rows.slice(0, options.limit).reverse().map(toMessage);
    return { messages: page, nextBefore: hasMore ? page[0]!.id : null };
  }

  async markJamGroupRead(accessToken: string, groupId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    await this.markRead(user.id, groupId);
  }

  private async markRead(userId: string, groupId: string): Promise<void> {
    await this.pool.query(
      "UPDATE jam_group_members SET last_read_at = clock_timestamp() WHERE group_id = $1 AND user_id = $2",
      [groupId, userId]
    );
  }

  async sendJamMessage(accessToken: string, groupId: string, body: string): Promise<JamMessage> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    return this.insertMessage(this.pool, groupId, user.id, user.displayName, body, "text");
  }

  async sendJamVoiceMessage(accessToken: string, groupId: string, audio: Buffer, durationMs: number): Promise<JamMessage> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    const file = await this.voiceStore.save(audio);
    try {
      return await this.insertMessage(this.pool, groupId, user.id, user.displayName, VOICE_MESSAGE_LABEL, "voice", {
        file,
        durationMs
      });
    } catch (error) {
      await this.voiceStore.remove(file);
      throw error;
    }
  }

  async getJamVoice(accessToken: string, messageId: string): Promise<Buffer | null> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<{ voice_file: string }>(
      `SELECT m.voice_file FROM jam_group_messages m
       JOIN jam_group_members me ON me.group_id = m.group_id AND me.user_id = $1 AND me.left_at IS NULL
       WHERE m.id = $2 AND m.voice_file IS NOT NULL AND ${noBlockBetween("m.sender_user_id")}`,
      [user.id, messageId]
    );
    const row = result.rows[0];
    return row ? this.voiceStore.read(row.voice_file) : null;
  }

  /** Posts a new traffic report as a system message in active jam groups close to it. */
  async announceTrafficReport(report: {
    latitude: number; longitude: number; reporterUserId: string; type: string; label: string; text: string | null;
  }): Promise<void> {
    const groups = await this.pool.query<{ id: string }>(
      `SELECT g.id FROM jam_groups g
       WHERE g.dissolved_at IS NULL AND ${JAM_ACTIVE_SQL}
         AND ST_DWithin(g.center, ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, $3 + g.length_meters / 2)`,
      [report.longitude, report.latitude, REPORT_NOTICE_DISTANCE_METERS]
    );
    const name = await this.pool.query<{ username: string }>(
      "SELECT COALESCE(nickname, username) AS username FROM profiles WHERE user_id = $1", [report.reporterUserId]
    );
    const username = name.rows[0]?.username ?? "Jemand";
    const body = `⚠️ ${username} meldet: ${report.label}${report.text ? ` – „${report.text}“` : ""}`;
    for (const group of groups.rows) {
      await this.insertMessage(this.pool, group.id, report.reporterUserId, username, body, "system", undefined, {
        code: "jam_report",
        args: { name: username, type: report.type, ...(report.text ? { text: report.text } : {}) }
      });
    }
  }

  /**
   * A driver reported a jam, often earlier than the detection can see it: opens a group there with
   * the reporter as member. A group already at that place only takes over the report.
   */
  async openGroupForReport(report: { reportId: string; latitude: number; longitude: number; reporterUserId: string }): Promise<void> {
    const source = await this.pool.query<{ bearing_degrees: number | null }>(
      "SELECT bearing_degrees FROM traffic_reports WHERE id = $1",
      [report.reportId]
    );
    const bearing = source.rows[0]?.bearing_degrees ?? null;
    const existing = await this.pool.query<StoredGroup>(
      `SELECT g.id, g.name, g.road, g.place_name FROM jam_groups g -- nearest active group
       WHERE g.dissolved_at IS NULL AND ${JAM_ACTIVE_SQL}
         AND ST_DWithin(g.center, ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, $3 + g.length_meters / 2)
         AND (g.bearing_degrees IS NULL OR $4::real IS NULL
              OR LEAST(ABS(g.bearing_degrees - $4::real), 360 - ABS(g.bearing_degrees - $4::real)) <= 60)
       ORDER BY ST_Distance(g.center, ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography)
       LIMIT 1`,
      [report.longitude, report.latitude, MATCH_DISTANCE_METERS, bearing]
    );
    const found = existing.rows[0];
    if (found) {
      await this.pool.query("UPDATE jam_groups SET source_report_id = $2 WHERE id = $1", [found.id, report.reportId]);
      await this.publishInvites(await this.storeInvites(this.pool, found, [report.reporterUserId]));
      return;
    }
    const recent = await this.pool.query(
      `SELECT 1 FROM jam_groups WHERE created_by = $1 AND started_at > now() - interval '${REPORT_GROUP_INTERVAL}' LIMIT 1`,
      [report.reporterUserId]
    );
    if (recent.rowCount) return;
    const name = await this.pool.query<{ username: string }>(
      "SELECT COALESCE(nickname, username) AS username FROM profiles WHERE user_id = $1", [report.reporterUserId]
    );
    const username = name.rows[0]?.username ?? "Jemand";
    const created = await this.pool.query<StoredGroup>(
      `INSERT INTO jam_groups (center, member_count, name, source_report_id, bearing_degrees, created_by)
       VALUES (ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, 1, $3, $4, $5, $6)
       RETURNING id, name, road, place_name`,
      [
        report.longitude, report.latitude,
        jamName({ centerLatitude: report.latitude, centerLongitude: report.longitude }),
        report.reportId, bearing, report.reporterUserId
      ]
    );
    const group = created.rows[0]!;
    await this.pool.query(
      "INSERT INTO jam_group_members (group_id, user_id, automatic) VALUES ($1, $2, false)",
      [group.id, report.reporterUserId]
    );
    await this.insertSystemMessage(this.pool, group.id, report.reporterUserId, `${username} ist der Gruppe beigetreten.`, "jam_joined");
    await this.inviteAroundReport({ ...group, latitude: report.latitude, longitude: report.longitude, bearing_degrees: bearing });
  }

  /** Runs with every detection, so drivers coming up behind the report get the invitation too. */
  private async inviteAroundReport(
    group: StoredGroup & { latitude: number; longitude: number; bearing_degrees: number | null }
  ): Promise<void> {
    const drivers = await this.pool.query<{
      user_id: string; latitude: number; longitude: number; bearing_degrees: number | null; slow: boolean;
    }>(
      `SELECT l.user_id, ST_Y(l.position::geometry)::float8 AS latitude, ST_X(l.position::geometry)::float8 AS longitude,
              l.bearing_degrees::float8 AS bearing_degrees, l.slow_since IS NOT NULL AS slow
       FROM current_driver_locations l
       JOIN profiles p ON p.user_id = l.user_id
       WHERE p.visibility_enabled
         AND l.updated_at >= now() - interval '90 seconds'
         AND ST_DWithin(l.position, ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, $3)`,
      [group.longitude, group.latitude, REPORT_INVITE_RADIUS_METERS]
    );
    const candidates = drivers.rows.filter((driver) => isReportInviteCandidate(
      { latitude: group.latitude, longitude: group.longitude, bearingDegrees: group.bearing_degrees },
      { latitude: driver.latitude, longitude: driver.longitude, bearingDegrees: driver.bearing_degrees, slow: driver.slow }
    ));
    if (candidates.length === 0) return;
    await this.publishInvites(await this.storeInvites(this.pool, group, candidates.map((driver) => driver.user_id)));
  }

  /** Whoever is or was a member decided already; everybody else gets an invitation once. */
  private async storeInvites(client: Pick<PoolClient, "query">, group: StoredGroup, userIds: string[]): Promise<JamInvitedEvent[]> {
    const invites = await client.query<{ user_id: string; created: boolean }>(
      `INSERT INTO jam_group_invites (group_id, user_id)
       SELECT $1, candidate FROM unnest($2::uuid[]) AS candidate
       WHERE NOT EXISTS (SELECT 1 FROM jam_group_members m WHERE m.group_id = $1 AND m.user_id = candidate)
       ON CONFLICT (group_id, user_id) DO UPDATE SET last_seen_at = now()
       RETURNING user_id, (xmax = 0) AS created`,
      [group.id, userIds]
    );
    return invites.rows.filter((invite) => invite.created).map((invite) => ({
      userId: invite.user_id, groupId: group.id, groupName: group.name, road: group.road, placeName: group.place_name
    }));
  }

  private async publishInvites(events: JamInvitedEvent[]): Promise<void> {
    for (const event of events) this.realtimeEvents?.publishJamInvited(event);
  }

  /**
   * Detects jams from slow drivers, keeps group ids stable by matching members and positions,
   * invites new slow drivers, marks groups whose jam is over and closes them later.
   */
  async runDetection(): Promise<void> {
    const candidates = await this.pool.query<{
      user_id: string; latitude: number; longitude: number; bearing_degrees: number | null; speed_kmh: number;
    }>(
      `SELECT l.user_id, ST_Y(l.position::geometry)::float8 AS latitude, ST_X(l.position::geometry)::float8 AS longitude,
              l.bearing_degrees::float8 AS bearing_degrees,
              (COALESCE(l.speed_meters_per_second, 0) * 3.6)::float8 AS speed_kmh
       FROM current_driver_locations l
       JOIN profiles p ON p.user_id = l.user_id
       WHERE p.visibility_enabled
         AND l.updated_at >= now() - interval '90 seconds'
         AND l.slow_since <= now() - interval '${SLOW_FOR}'`
    );
    const drivers: SlowDriver[] = candidates.rows.map((row) => ({
      userId: row.user_id,
      latitude: row.latitude,
      longitude: row.longitude,
      bearingDegrees: row.bearing_degrees,
      speedKmh: row.speed_kmh
    }));
    const clusters = findJamClusters(drivers);

    const groups = await this.pool.query<{
      id: string; name: string; road: string | null; place_name: string | null; latitude: number; longitude: number;
      member_ids: string[] | null; bearing_degrees: number | null; report_active: boolean;
    }>(
      `SELECT g.id, g.name, g.road, g.place_name, g.bearing_degrees::float8 AS bearing_degrees,
              EXISTS (SELECT 1 FROM traffic_reports r WHERE r.id = g.source_report_id AND r.expires_at > now()) AS report_active,
              ST_Y(g.center::geometry)::float8 AS latitude, ST_X(g.center::geometry)::float8 AS longitude,
              (SELECT array_agg(known.user_id) FROM (
                 SELECT m.user_id FROM jam_group_members m WHERE m.group_id = g.id
                 UNION SELECT i.user_id FROM jam_group_invites i WHERE i.group_id = g.id
               ) known) AS member_ids
       FROM jam_groups g WHERE g.dissolved_at IS NULL`
    );
    const unmatched = new Map(groups.rows.map((group) => [group.id, group]));

    for (const cluster of clusters) {
      const ids = new Set(cluster.members.map((member) => member.userId));
      let best: { id: string; name: string } | null = null;
      let bestOverlap = 0;
      for (const group of unmatched.values()) {
        const overlap = (group.member_ids ?? []).filter((id) => ids.has(id)).length;
        if (overlap > bestOverlap) {
          best = group;
          bestOverlap = overlap;
        }
      }
      if (!best) {
        best = [...unmatched.values()].find((group) =>
          distanceMeters(group, { latitude: cluster.centerLatitude, longitude: cluster.centerLongitude }) <=
            MATCH_DISTANCE_METERS
        ) ?? null;
      }
      if (best) unmatched.delete(best.id);
      await this.storeCluster(best, cluster);
    }

    for (const group of groups.rows) if (group.report_active) await this.inviteAroundReport(group);

    for (const group of unmatched.values()) {
      // While its report runs, a reported jam counts as going on even without slow drivers.
      if (group.report_active) continue;
      // The group stays open; a new jam at the same place reuses it and clears this mark again.
      await this.pool.query(
        "UPDATE jam_groups SET below_threshold_since = COALESCE(below_threshold_since, now()) WHERE id = $1",
        [group.id]
      );
      await this.resolveBets(group.id);
    }
    await this.updateClearing();
    await this.finishDueSlfRounds();
    await this.closeEndedGroups();
  }

  /**
   * Deletes groups whose jam has been over for the closing time, with members, messages and voice files.
   * Also removes groups dissolved by older server versions.
   */
  async closeEndedGroups(): Promise<number> {
    const closed = await this.pool.query<{ group_id: string; voice_file: string | null }>(
      `WITH closed AS (
         DELETE FROM jam_groups
         WHERE dissolved_at IS NOT NULL OR below_threshold_since <= now() - $1 * interval '1 hour'
         RETURNING id
       )
       SELECT c.id AS group_id, m.voice_file
       FROM closed c LEFT JOIN jam_group_messages m ON m.group_id = c.id AND m.voice_file IS NOT NULL`,
      [this.closeAfterHours]
    );
    for (const row of closed.rows) if (row.voice_file) await this.voiceStore.remove(row.voice_file);
    return new Set(closed.rows.map((row) => row.group_id)).size;
  }

  private async storeCluster(existing: { id: string; name: string } | null, cluster: JamCluster): Promise<void> {
    const client = await this.pool.connect();
    const invited: JamInvitedEvent[] = [];
    try {
      await client.query("BEGIN");
      const values = [
        coarse(cluster.centerLongitude), coarse(cluster.centerLatitude), JSON.stringify(cluster.path),
        cluster.members.length, cluster.lengthMeters, cluster.averageSpeedKmh
      ];
      const stored = existing
        ? await client.query<StoredGroup>(
          `UPDATE jam_groups SET center = ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, path = $3,
             member_count = $4, length_meters = $5, average_speed_kmh = $6, updated_at = now(),
             -- Every 5 minutes the previous length is kept for the trend (SET reads the old values).
             trend_length_meters = CASE WHEN trend_at IS NULL OR trend_at <= now() - interval '5 minutes'
               THEN length_meters ELSE trend_length_meters END,
             trend_at = CASE WHEN trend_at IS NULL OR trend_at <= now() - interval '5 minutes' THEN now() ELSE trend_at END,
             below_threshold_since = NULL,
             bearing_degrees = COALESCE($8, bearing_degrees)
           WHERE id = $7 RETURNING id, name, road, place_name`,
          [...values, existing.id, cluster.bearingDegrees]
        )
        : await client.query<StoredGroup>(
          `INSERT INTO jam_groups (center, path, member_count, length_meters, average_speed_kmh, name, bearing_degrees)
           VALUES (ST_SetSRID(ST_MakePoint($1, $2), 4326)::geography, $3, $4, $5, $6, $7, $8)
           RETURNING id, name, road, place_name`,
          [...values, jamName(cluster), cluster.bearingDegrees]
        );
      const group = stored.rows[0]!;
      invited.push(...await this.storeInvites(client, group, cluster.members.map((member) => member.userId)));
      await client.query("COMMIT");
    } catch (error) {
      await client.query("ROLLBACK");
      throw error;
    } finally {
      client.release();
    }
    await this.publishInvites(invited);
  }

  private async insertSystemMessage(
    client: Pick<PoolClient, "query">,
    groupId: string,
    userId: string,
    body: string,
    code: string
  ) {
    const name = await client.query<{ username: string }>("SELECT COALESCE(nickname, username) AS username FROM profiles WHERE user_id = $1", [userId]);
    const username = name.rows[0]?.username ?? "?";
    return this.insertMessage(client, groupId, userId, username, body, "system", undefined, { code, args: { name: username } });
  }

  private async insertMessage(
    client: Pick<PoolClient, "query">,
    groupId: string,
    senderUserId: string,
    senderUsername: string,
    body: string,
    kind: "text" | "system" | "voice",
    voice?: { file: string; durationMs: number },
    system?: { code: string; args: Record<string, string> }
  ): Promise<JamMessage> {
    const inserted = await client.query<{ id: string; created_at: Date }>(
      `INSERT INTO jam_group_messages (group_id, sender_user_id, body, kind, voice_file, voice_duration_ms, system_code, system_args)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8) RETURNING id, created_at`,
      [groupId, senderUserId, body, kind, voice?.file ?? null, voice?.durationMs ?? null,
        system?.code ?? null, system ? JSON.stringify(system.args) : null]
    );
    const message: JamMessage = {
      id: inserted.rows[0]!.id,
      groupId,
      senderUserId,
      senderUsername,
      body,
      kind,
      voiceDurationMs: voice?.durationMs ?? null,
      systemCode: system?.code ?? null,
      systemArgs: system?.args ?? null,
      createdAt: inserted.rows[0]!.created_at.toISOString(),
      senderDistanceMeters: null
    };
    const recipients = await client.query<{ user_id: string }>(
      `SELECT m.user_id FROM jam_group_members m
       WHERE m.group_id = $2 AND m.left_at IS NULL AND ${noBlockBetween("m.user_id")}`,
      [senderUserId, groupId]
    );
    this.realtimeEvents?.publishJamMessageCreated({
      recipientUserIds: recipients.rows.map((row) => row.user_id),
      message
    });
    return message;
  }

  private async findGroup(userId: string, groupId: string): Promise<JamGroupSummary> {
    const result = await this.pool.query<GroupRow>(`${GROUP_SELECT} WHERE g.id = $2 AND g.dissolved_at IS NULL`, [userId, groupId]);
    const row = result.rows[0];
    if (!row) throw new NotFoundError("Jam group not found");
    return toSummary(row, this.closeAfterHours);
  }

  /** Stau-Tipp: one guess per member while the jam is going on; announced in the group. */
  async placeBet(accessToken: string, groupId: string, minutes: number): Promise<JamBetsView> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    const open = await this.pool.query(
      `SELECT 1 FROM jam_groups g WHERE g.id = $1 AND g.dissolved_at IS NULL AND ${JAM_ACTIVE_SQL}`,
      [groupId]
    );
    if (open.rowCount === 0) throw new JamBetClosedError("The jam is over");
    const inserted = await this.pool.query(
      `INSERT INTO jam_bets (group_id, user_id, minutes) VALUES ($1, $2, $3)
       ON CONFLICT (group_id, user_id) DO NOTHING`,
      [groupId, user.id, minutes]
    );
    if (inserted.rowCount) {
      await this.insertMessage(this.pool, groupId, user.id, user.displayName, `${user.displayName} tippt: weiter in ${minutes} Min.`, "system", undefined,
        { code: "jam_bet", args: { name: user.displayName, minutes: String(minutes) } });
    }
    return this.listBets(accessToken, groupId);
  }

  async listBets(accessToken: string, groupId: string): Promise<JamBetsView> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    const rows = await this.pool.query<{ user_id: string; username: string; minutes: number; created_at: Date }>(
      `SELECT b.user_id, COALESCE(p.nickname, p.username) AS username, b.minutes, b.created_at
       FROM jam_bets b JOIN profiles p ON p.user_id = b.user_id
       WHERE b.group_id = $1 ORDER BY b.created_at`,
      [groupId]
    );
    const state = await this.pool.query<{ open: boolean }>(
      `SELECT ${JAM_ACTIVE_SQL} AS open FROM jam_groups g WHERE g.id = $1`,
      [groupId]
    );
    return {
      open: state.rows[0]?.open ?? false,
      ownMinutes: rows.rows.find((row) => row.user_id === user.id)?.minutes ?? null,
      bets: rows.rows.map((row) => ({ username: row.username, minutes: row.minutes, createdAt: row.created_at.toISOString() }))
    };
  }

  /**
   * Once the jam counts as over: the closest guess wins, announced as a system message. Taking the
   * guesses out of the table makes sure this happens only once, however often the detection runs.
   */
  private async resolveBets(groupId: string): Promise<void> {
    const taken = await this.pool.query<{ user_id: string; username: string; minutes: number; created_at: Date; ended_at: Date }>(
      `DELETE FROM jam_bets b USING jam_groups g, profiles p
       WHERE b.group_id = $1 AND g.id = b.group_id AND p.user_id = b.user_id AND NOT ${JAM_ACTIVE_SQL}
       RETURNING b.user_id, COALESCE(p.nickname, p.username) AS username, b.minutes, b.created_at,
                 g.below_threshold_since AS ended_at`,
      [groupId]
    );
    const endedAt = taken.rows[0]?.ended_at;
    if (!endedAt) return;
    const result = resolveBets(
      taken.rows.map((row) => ({ userId: row.user_id, username: row.username, minutes: row.minutes, createdAt: row.created_at })),
      endedAt
    );
    if (!result) return;
    const { winner, actualMinutes } = result;
    await this.insertMessage(this.pool, groupId, winner.userId, winner.username,
      `Stau-Tipp: ${winner.username} gewinnt (Tipp ${winner.minutes} Min., tatsächlich ${actualMinutes} Min.)`, "system", undefined,
      { code: "jam_bet_result", args: { name: winner.username, minutes: String(winner.minutes), actual: String(actualMinutes) } });
  }

  async getSlfRound(accessToken: string, groupId: string): Promise<SlfRoundView | null> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    await this.finishDueSlfRounds(groupId);
    return this.slfRoundView(user.id, groupId);
  }

  async startSlfRound(accessToken: string, groupId: string): Promise<SlfRoundView | null> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    await this.finishDueSlfRounds(groupId);
    const letter = pickSlfLetter();
    const started = await this.pool.query(
      `INSERT INTO jam_slf_rounds (group_id, letter, ends_at)
       VALUES ($1, $2, now() + make_interval(secs => $3))
       ON CONFLICT (group_id) WHERE finished_at IS NULL DO NOTHING`,
      [groupId, letter, SLF_ROUND_SECONDS]
    );
    if (!started.rowCount) throw new JamSlfStateError("A round is already open");
    await this.insertMessage(this.pool, groupId, user.id, user.displayName,
      `${user.displayName} startet Stadt-Land-Fluss mit dem Buchstaben ${letter}.`, "system", undefined,
      { code: "jam_slf_started", args: { name: user.displayName, letter } });
    return this.slfRoundView(user.id, groupId);
  }

  async answerSlfRound(accessToken: string, groupId: string, input: Record<string, unknown>): Promise<SlfRoundView | null> {
    const user = await this.auth.getProfile(accessToken);
    await this.requireMember(user.id, groupId);
    const open = await this.pool.query<{ id: string; letter: string }>(
      "SELECT id, letter FROM jam_slf_rounds WHERE group_id = $1 AND finished_at IS NULL AND ends_at > now()",
      [groupId]
    );
    const round = open.rows[0];
    if (!round) throw new JamSlfStateError("No round is open");
    await this.pool.query(
      `INSERT INTO jam_slf_answers (round_id, user_id, answers) VALUES ($1, $2, $3)
       ON CONFLICT (round_id, user_id) DO NOTHING`,
      [round.id, user.id, JSON.stringify(normalizeSlfAnswers(input, round.letter))]
    );
    // Everybody has answered: no need to wait for the time.
    const missing = await this.pool.query(
      `SELECT 1 FROM jam_group_members m
       WHERE m.group_id = $1 AND m.left_at IS NULL
         AND NOT EXISTS (SELECT 1 FROM jam_slf_answers a WHERE a.round_id = $2 AND a.user_id = m.user_id)
       LIMIT 1`,
      [groupId, round.id]
    );
    if (missing.rowCount === 0) await this.finishSlfRound(round.id);
    return this.slfRoundView(user.id, groupId);
  }

  private async slfRoundView(userId: string, groupId: string): Promise<SlfRoundView | null> {
    const rounds = await this.pool.query<{ id: string; letter: string; finished_at: Date | null; seconds_left: number; members: number }>(
      `SELECT r.id, r.letter, r.finished_at,
              GREATEST(0, CEIL(EXTRACT(EPOCH FROM r.ends_at - now())))::int AS seconds_left,
              (SELECT COUNT(*)::int FROM jam_group_members m WHERE m.group_id = r.group_id AND m.left_at IS NULL) AS members
       FROM jam_slf_rounds r WHERE r.group_id = $1 ORDER BY r.created_at DESC LIMIT 1`,
      [groupId]
    );
    const round = rounds.rows[0];
    if (!round) return null;
    const answers = await this.pool.query<{ user_id: string; username: string; answers: SlfAnswers; points: number | null }>(
      `SELECT a.user_id, COALESCE(p.nickname, p.username) AS username, a.answers, a.points
       FROM jam_slf_answers a JOIN profiles p ON p.user_id = a.user_id
       WHERE a.round_id = $1 ORDER BY a.points DESC NULLS LAST, username`,
      [round.id]
    );
    const open = round.finished_at === null;
    return {
      id: round.id,
      letter: round.letter,
      open,
      secondsLeft: open ? round.seconds_left : 0,
      answered: answers.rows.some((row) => row.user_id === userId),
      answeredCount: answers.rows.length,
      memberCount: round.members,
      // Answers stay hidden while others can still copy them.
      results: open ? [] : answers.rows.map((row) => ({ username: row.username, ...row.answers, points: row.points ?? 0 }))
    };
  }

  private async finishDueSlfRounds(groupId?: string): Promise<void> {
    const due = await this.pool.query<{ id: string }>(
      `SELECT id FROM jam_slf_rounds
       WHERE finished_at IS NULL AND ends_at <= now() AND ($1::uuid IS NULL OR group_id = $1)`,
      [groupId ?? null]
    );
    for (const round of due.rows) await this.finishSlfRound(round.id);
  }

  /** Scores the round once and writes the result as a system message into the group. */
  private async finishSlfRound(roundId: string): Promise<void> {
    const claimed = await this.pool.query<{ group_id: string; letter: string }>(
      "UPDATE jam_slf_rounds SET finished_at = now() WHERE id = $1 AND finished_at IS NULL RETURNING group_id, letter",
      [roundId]
    );
    const round = claimed.rows[0];
    if (!round) return;
    const rows = await this.pool.query<{ user_id: string; username: string; answers: SlfAnswers }>(
      `SELECT a.user_id, COALESCE(p.nickname, p.username) AS username, a.answers
       FROM jam_slf_answers a JOIN profiles p ON p.user_id = a.user_id WHERE a.round_id = $1`,
      [roundId]
    );
    const points = scoreSlf(rows.rows.map((row) => row.answers));
    for (const [index, row] of rows.rows.entries()) {
      await this.pool.query("UPDATE jam_slf_answers SET points = $3 WHERE round_id = $1 AND user_id = $2", [roundId, row.user_id, points[index]]);
    }
    const best = rows.rows
      .map((row, index) => ({ row, points: points[index]! }))
      .sort((a, b) => b.points - a.points);
    const first = best[0];
    // A message needs a sender: the best player, or nobody to announce when nobody answered.
    if (!first) return;
    const scores = best.map((entry) => `${entry.row.username} ${entry.points}`).join(", ");
    await this.insertMessage(this.pool, round.group_id, first.row.user_id, first.row.username,
      `Stadt-Land-Fluss (${round.letter}): ${scores}`, "system", undefined,
      { code: "jam_slf_result", args: { letter: round.letter, scores } });
  }

  private async requireMember(userId: string, groupId: string): Promise<void> {
    const result = await this.pool.query(
      "SELECT 1 FROM jam_group_members WHERE group_id = $1 AND user_id = $2 AND left_at IS NULL",
      [groupId, userId]
    );
    if (result.rowCount === 0) throw new NotJamMemberError("Not a member");
  }
}

/** Fallback name; the app replaces it with the place name from the phone's geocoder. */
function jamName(cluster: Pick<JamCluster, "centerLatitude" | "centerLongitude">): string {
  const format = (value: number) => value.toFixed(2).replace(".", ",");
  return `Stau bei ${format(cluster.centerLatitude)}° N, ${format(cluster.centerLongitude)}° O`;
}

function toSummary(row: GroupRow, closeAfterHours: number): JamGroupSummary {
  const estimate = estimateJam({
    lengthMeters: row.length_meters,
    averageSpeedKmh: row.average_speed_kmh,
    memberCount: row.member_count,
    lanes: row.lanes,
    earlierLengthMeters: row.trend_length_meters
  });
  return {
    id: row.id,
    name: row.name,
    centerLatitude: row.center_latitude,
    centerLongitude: row.center_longitude,
    path: row.path,
    memberCount: row.active_members,
    lengthMeters: row.length_meters,
    averageSpeedKmh: Math.round(row.average_speed_kmh),
    ...estimate,
    road: row.road,
    placeName: row.place_name,
    startedAt: row.started_at.toISOString(),
    closesAt: jamGroupClosesAt(row.below_threshold_since, closeAfterHours)?.toISOString() ?? null,
    distanceMeters: row.distance_meters,
    membership: row.membership,
    invited: row.invited,
    bearingDegrees: row.bearing_degrees,
    clearing: row.clearing_since !== null,
    unreadCount: row.unread_count,
    members: row.members ?? []
  };
}

function toMessage(row: MessageRow): JamMessage {
  return {
    id: row.id,
    groupId: row.group_id,
    senderUserId: row.sender_user_id,
    senderUsername: row.sender_username,
    body: row.body,
    kind: row.kind,
    voiceDurationMs: row.voice_duration_ms,
    systemCode: row.system_code,
    systemArgs: row.system_args,
    createdAt: row.created_at.toISOString(),
    senderDistanceMeters: row.sender_distance_meters
  };
}
