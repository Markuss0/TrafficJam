import type { Pool } from "pg";
import { badgesFor, type DriverStats, MAX_POINTS_PER_DAY, MAX_POINTS_PER_REPORT, MAX_POINTS_PER_VOTER_PER_DAY } from "./points.js";
import type { AuthOperations } from "../auth/types.js";
import { InvalidTargetError, NotFoundError, type ReportInput } from "../chat/types.js";
import { coarse, distanceMeters } from "../jams/cluster.js";
import { TrafficReportRateLimiter } from "../rate-limit.js";
import type { RealtimeEventBus } from "../realtime/events.js";
import { MAX_PHOTO_EDGE_PIXELS, stripJpegMetadata } from "./photo.js";
import { ReportPhotoStore } from "./photo-store.js";
import {
  type CreateTrafficReportInput,
  InvalidPhotoError,
  LocationRequiredError,
  MAX_REPORT_PLACEMENT_METERS,
  REPORT_LIFETIME_MINUTES,
  ReportTooFarError,
  type TrafficReport,
  type TrafficReportOperations,
  type TrafficReportType,
  type TrafficReportVote,
  type VoiceReportInput,
  type VoiceReportResult
} from "./types.js";
import { MAX_TRANSCRIPT_LENGTH, VoiceReportClassifier } from "./voice-classifier.js";

/** A report is removed when this many drivers say "Weg" (and they outnumber "Noch da"). */
const GONE_VOTES_TO_REMOVE = 2;
/** Confirmations can extend a report up to this age. */
const MAX_REPORT_AGE = "4 hours";
/** The photo can be added shortly after creating the report. */
const PHOTO_WINDOW = "15 minutes";
/** Drivers who were seen this recently get live updates about reports near them. */
const RECENT_DRIVER = "10 minutes";

// $1 is the reading user; `other` is the SQL expression of the other user.
function noBlockBetween(other: string): string {
  return `NOT EXISTS (
    SELECT 1 FROM user_blocks b
    WHERE (b.blocker_user_id = $1 AND b.blocked_user_id = ${other})
       OR (b.blocker_user_id = ${other} AND b.blocked_user_id = $1)
  )`;
}

interface ReportRow {
  id: string;
  type: TrafficReportType;
  latitude: number;
  longitude: number;
  bearing_degrees: number | null;
  text: string | null;
  has_photo: boolean;
  reporter_username: string;
  mine: boolean;
  created_at: Date;
  expires_at: Date;
  distance_meters: number | null;
  same_direction: boolean;
  confirmations: number;
  gone_votes: number;
  my_vote: TrafficReportVote | null;
}

// Active reports the user $1 may see: their own, and others' within their nearby radius.
const REPORT_SELECT = `
  SELECT r.id, r.type,
         ST_Y(r.position::geometry)::float8 AS latitude,
         ST_X(r.position::geometry)::float8 AS longitude,
         r.bearing_degrees, r.text, r.photo_file IS NOT NULL AS has_photo,
         COALESCE(p.nickname, p.username) AS reporter_username, r.reporter_user_id = $1 AS mine,
         r.created_at, r.expires_at,
         (round(ST_Distance(r.position, own.position) / 100) * 100)::int AS distance_meters,
         (own.bearing_degrees IS NULL OR r.bearing_degrees IS NULL OR LEAST(
            abs(own.bearing_degrees - r.bearing_degrees),
            360 - abs(own.bearing_degrees - r.bearing_degrees)) < 90) AS same_direction,
         (SELECT count(*)::int FROM traffic_report_votes v WHERE v.report_id = r.id AND v.vote = 'still_there')
           AS confirmations,
         (SELECT count(*)::int FROM traffic_report_votes v WHERE v.report_id = r.id AND v.vote = 'gone') AS gone_votes,
         (SELECT v.vote FROM traffic_report_votes v WHERE v.report_id = r.id AND v.user_id = $1) AS my_vote
  FROM traffic_reports r
  JOIN profiles p ON p.user_id = r.reporter_user_id
  JOIN profiles own_profile ON own_profile.user_id = $1
  LEFT JOIN current_driver_locations own ON own.user_id = $1
  WHERE r.expires_at > now()
    AND (r.reporter_user_id = $1 OR (
      own.position IS NOT NULL
      AND ST_DWithin(r.position, own.position, own_profile.nearby_radius_meters)
      AND ${noBlockBetween("r.reporter_user_id")}
    ))`;

export class TrafficReportService implements TrafficReportOperations {
  constructor(
    private readonly pool: Pool,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus,
    private readonly photoStore: ReportPhotoStore = new ReportPhotoStore(),
    private readonly rateLimiter: TrafficReportRateLimiter = new TrafficReportRateLimiter(),
    private readonly voiceClassifier: VoiceReportClassifier = new VoiceReportClassifier()
  ) {}

  get voiceUsesAi(): boolean {
    return this.voiceClassifier.usesAi;
  }

  async createVoiceReport(accessToken: string, input: VoiceReportInput): Promise<VoiceReportResult> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.voiceClassifier.classify(user.id, input.turns);
    if (!result.type) return { status: "unclear", question: result.question, language: result.language };
    // Stored as said: the AI summary (with the place hint) in the spoken language, else the last sentence.
    const text = (result.summary
      ? [result.summary, result.locationHint].filter(Boolean).join(" – ")
      : input.turns.at(-1) ?? ""
    ).slice(0, MAX_TRANSCRIPT_LENGTH).trim() || null;
    const report = await this.createReport(accessToken, {
      type: result.type,
      text,
      ...(input.position ? { position: input.position } : {})
    });
    return { status: "created", report, language: result.language, source: result.source };
  }

  async createReport(accessToken: string, input: CreateTrafficReportInput): Promise<TrafficReport> {
    const user = await this.auth.getProfile(accessToken);
    const own = await this.pool.query<{ latitude: number; longitude: number; bearing_degrees: number | null }>(
      `SELECT ST_Y(position::geometry)::float8 AS latitude, ST_X(position::geometry)::float8 AS longitude,
              bearing_degrees::float8 AS bearing_degrees
       FROM current_driver_locations WHERE user_id = $1 AND updated_at >= now() - interval '5 minutes'`,
      [user.id]
    );
    const position = own.rows[0];
    if (!position) throw new LocationRequiredError("No current location");
    const place = input.position ?? position;
    if (input.position && distanceMeters(position, input.position) > MAX_REPORT_PLACEMENT_METERS) {
      throw new ReportTooFarError("Report place is too far away");
    }
    this.rateLimiter.checkReport(user.id);
    // The direction stays the reporter's driving direction, also for a moved pin.
    const bearing = position.bearing_degrees === null ? null : Math.round(position.bearing_degrees / 10) * 10 % 360;
    const latitude = coarse(place.latitude);
    const longitude = coarse(place.longitude);
    const inserted = await this.pool.query<{ id: string }>(
      `INSERT INTO traffic_reports (reporter_user_id, type, position, bearing_degrees, text, expires_at)
       VALUES ($1, $2, ST_SetSRID(ST_MakePoint($3, $4), 4326)::geography, $5, $6, now() + make_interval(mins => $7))
       RETURNING id`,
      [user.id, input.type, longitude, latitude, bearing, input.text, REPORT_LIFETIME_MINUTES[input.type]]
    );
    const reportId = inserted.rows[0]!.id;
    await this.notifyNearby(reportId, {
      type: input.type, text: input.text, latitude, longitude, reporterUserId: user.id
    });
    return this.findReport(user.id, reportId);
  }

  async attachPhoto(accessToken: string, reportId: string, jpeg: Buffer): Promise<TrafficReport> {
    const user = await this.auth.getProfile(accessToken);
    const { data, width, height } = stripJpegMetadata(jpeg);
    if (Math.max(width, height) > MAX_PHOTO_EDGE_PIXELS) {
      throw new InvalidPhotoError(`Photo must be at most ${MAX_PHOTO_EDGE_PIXELS} px`);
    }
    const current = await this.pool.query<{ photo_file: string | null }>(
      `SELECT photo_file FROM traffic_reports
       WHERE id = $1 AND reporter_user_id = $2 AND expires_at > now() AND created_at > now() - interval '${PHOTO_WINDOW}'`,
      [reportId, user.id]
    );
    if (current.rows.length === 0) throw new NotFoundError("Report not found");
    const file = await this.photoStore.save(data);
    try {
      await this.pool.query("UPDATE traffic_reports SET photo_file = $2 WHERE id = $1", [reportId, file]);
    } catch (error) {
      await this.photoStore.remove(file);
      throw error;
    }
    const previous = current.rows[0]!.photo_file;
    if (previous) await this.photoStore.remove(previous);
    await this.notifyNearby(reportId);
    return this.findReport(user.id, reportId);
  }

  async listReports(accessToken: string): Promise<TrafficReport[]> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<ReportRow>(
      `${REPORT_SELECT}
       ORDER BY same_direction DESC, ST_Distance(r.position, own.position) NULLS FIRST, r.created_at DESC
       LIMIT 100`,
      [user.id]
    );
    return result.rows.map(toReport);
  }

  async getPhoto(accessToken: string, reportId: string): Promise<Buffer | null> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<{ photo_file: string }>(
      `SELECT photo_file FROM traffic_reports WHERE photo_file IS NOT NULL AND id IN (
         SELECT id FROM (${REPORT_SELECT}) visible WHERE visible.id = $2
       )`,
      [user.id, reportId]
    );
    const row = result.rows[0];
    return row ? this.photoStore.read(row.photo_file) : null;
  }

  async getDriverStats(accessToken: string, userId: string | null): Promise<DriverStats> {
    const user = await this.auth.getProfile(accessToken);
    const target = userId ?? user.id;
    if (target !== user.id) {
      const blocked = await this.pool.query(
        `SELECT 1 FROM user_blocks b
         WHERE (b.blocker_user_id = $1 AND b.blocked_user_id = $2) OR (b.blocker_user_id = $2 AND b.blocked_user_id = $1)`,
        [user.id, target]
      );
      if (blocked.rowCount) throw new NotFoundError("Driver not found");
    }
    const result = await this.pool.query<{ points: number; confirmed: number; confirmed_jams: number }>(
      `SELECT count(*)::int AS points, count(DISTINCT report_id)::int AS confirmed,
              (count(DISTINCT report_id) FILTER (WHERE report_type = 'jam'))::int AS confirmed_jams
       FROM report_points WHERE reporter_user_id = $1`,
      [target]
    );
    const row = result.rows[0]!;
    return { points: row.points, confirmedReports: row.confirmed, badges: badgesFor(row.confirmed, row.confirmed_jams) };
  }

  /** A confirmation by another driver earns a point, within the limits in points.ts. */
  private async awardPoint(reportId: string, voterUserId: string): Promise<void> {
    await this.pool.query(
      `INSERT INTO report_points (report_id, reporter_user_id, voter_user_id, report_type)
       SELECT r.id, r.reporter_user_id, $2, r.type FROM traffic_reports r
       WHERE r.id = $1
         AND NOT EXISTS (SELECT 1 FROM user_reports abuse WHERE abuse.traffic_report_id = r.id)
         AND (SELECT count(*) FROM report_points p WHERE p.report_id = r.id) < $3
         AND (SELECT count(*) FROM report_points p WHERE p.reporter_user_id = r.reporter_user_id AND p.voter_user_id = $2
              AND p.created_at > now() - interval '1 day') < $4
         AND (SELECT count(*) FROM report_points p WHERE p.reporter_user_id = r.reporter_user_id
              AND p.created_at > now() - interval '1 day') < $5
       ON CONFLICT (report_id, voter_user_id) DO NOTHING`,
      [reportId, voterUserId, MAX_POINTS_PER_REPORT, MAX_POINTS_PER_VOTER_PER_DAY, MAX_POINTS_PER_DAY]
    );
  }

  async vote(accessToken: string, reportId: string, vote: TrafficReportVote): Promise<TrafficReport | null> {
    const user = await this.auth.getProfile(accessToken);
    const report = await this.findReport(user.id, reportId);
    if (report.mine) throw new InvalidTargetError("Cannot vote on own report");
    await this.pool.query(
      `INSERT INTO traffic_report_votes (report_id, user_id, vote) VALUES ($1, $2, $3)
       ON CONFLICT (report_id, user_id) DO UPDATE SET vote = EXCLUDED.vote, created_at = now()`,
      [reportId, user.id, vote]
    );
    if (vote === "still_there") {
      // "Noch da" starts the lifetime again, up to a maximum age.
      await this.pool.query(
        `UPDATE traffic_reports
         SET expires_at = LEAST(created_at + interval '${MAX_REPORT_AGE}',
                                GREATEST(expires_at, now() + make_interval(mins => $2)))
         WHERE id = $1`,
        [reportId, REPORT_LIFETIME_MINUTES[report.type]]
      );
      await this.awardPoint(reportId, user.id);
    } else {
      await this.pool.query("DELETE FROM report_points WHERE report_id = $1 AND voter_user_id = $2", [reportId, user.id]);
      const removed = await this.pool.query(
        `UPDATE traffic_reports r SET expires_at = now()
         WHERE r.id = $1 AND (
           SELECT count(*) FILTER (WHERE vote = 'gone') >= $2
              AND count(*) FILTER (WHERE vote = 'gone') > count(*) FILTER (WHERE vote = 'still_there')
           FROM traffic_report_votes WHERE report_id = r.id
         )`,
        [reportId, GONE_VOTES_TO_REMOVE]
      );
      // Most drivers say it is not there: a false report keeps no points.
      if (removed.rowCount) await this.pool.query("DELETE FROM report_points WHERE report_id = $1", [reportId]);
    }
    await this.notifyNearby(reportId);
    return this.findReport(user.id, reportId).catch((error: unknown) => {
      if (error instanceof NotFoundError) return null;
      throw error;
    });
  }

  async deleteReport(accessToken: string, reportId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    const recipients = await this.nearbyRecipients(reportId);
    const deleted = await this.pool.query<{ photo_file: string | null }>(
      "DELETE FROM traffic_reports WHERE id = $1 AND reporter_user_id = $2 RETURNING photo_file",
      [reportId, user.id]
    );
    const row = deleted.rows[0];
    if (!row) throw new NotFoundError("Report not found");
    if (row.photo_file) await this.photoStore.remove(row.photo_file);
    this.realtimeEvents?.publishTrafficReportChanged({ recipientUserIds: recipients, reportId });
  }

  async reportAbuse(
    accessToken: string,
    reportId: string,
    input: Pick<ReportInput, "reason" | "details">
  ): Promise<{ id: string }> {
    const user = await this.auth.getProfile(accessToken);
    const report = await this.pool.query<{ reporter_user_id: string }>(
      "SELECT reporter_user_id FROM traffic_reports WHERE id = $1",
      [reportId]
    );
    const reporter = report.rows[0]?.reporter_user_id;
    if (!reporter) throw new NotFoundError("Report not found");
    if (reporter === user.id) throw new InvalidTargetError("Cannot report yourself");
    const result = await this.pool.query<{ id: string }>(
      `INSERT INTO user_reports (reporter_user_id, reported_user_id, traffic_report_id, reason, details)
       VALUES ($1, $2, $3, $4, $5) RETURNING id`,
      [user.id, reporter, reportId, input.reason, input.details ?? null]
    );
    // A report other drivers complain about earns nothing.
    await this.pool.query("DELETE FROM report_points WHERE report_id = $1", [reportId]);
    return { id: result.rows[0]!.id };
  }

  private async findReport(userId: string, reportId: string): Promise<TrafficReport> {
    const result = await this.pool.query<ReportRow>(`${REPORT_SELECT} AND r.id = $2`, [userId, reportId]);
    const row = result.rows[0];
    if (!row) throw new NotFoundError("Report not found");
    return toReport(row);
  }

  /** Recently seen drivers who have the report within their radius (and the reporter). */
  private async nearbyRecipients(reportId: string): Promise<string[]> {
    const result = await this.pool.query<{ user_id: string }>(
      `SELECT l.user_id FROM traffic_reports r
       JOIN current_driver_locations l ON l.updated_at >= now() - interval '${RECENT_DRIVER}'
       JOIN profiles p ON p.user_id = l.user_id
       WHERE r.id = $1
         AND ST_DWithin(r.position, l.position, p.nearby_radius_meters)
         AND NOT EXISTS (
           SELECT 1 FROM user_blocks b
           WHERE (b.blocker_user_id = r.reporter_user_id AND b.blocked_user_id = l.user_id)
              OR (b.blocker_user_id = l.user_id AND b.blocked_user_id = r.reporter_user_id)
         )
       UNION SELECT reporter_user_id FROM traffic_reports WHERE id = $1`,
      [reportId]
    );
    return result.rows.map((row) => row.user_id);
  }

  private async notifyNearby(
    reportId: string,
    created?: { type: TrafficReportType; text: string | null; latitude: number; longitude: number; reporterUserId: string }
  ): Promise<void> {
    this.realtimeEvents?.publishTrafficReportChanged({
      recipientUserIds: await this.nearbyRecipients(reportId),
      reportId,
      ...(created ? { created } : {})
    });
  }
}

function toReport(row: ReportRow): TrafficReport {
  return {
    id: row.id,
    type: row.type,
    latitude: row.latitude,
    longitude: row.longitude,
    bearingDegrees: row.bearing_degrees,
    text: row.text,
    hasPhoto: row.has_photo,
    reporterUsername: row.reporter_username,
    mine: row.mine,
    createdAt: row.created_at.toISOString(),
    expiresAt: row.expires_at.toISOString(),
    distanceMeters: row.distance_meters,
    sameDirection: row.same_direction,
    confirmations: row.confirmations,
    goneVotes: row.gone_votes,
    myVote: row.my_vote
  };
}
