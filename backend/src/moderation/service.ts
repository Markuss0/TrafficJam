import type { Pool } from "pg";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import type { RealtimeEventBus } from "../realtime/events.js";
import { MessageFilter } from "./filter.js";

/** Strikes older than this no longer count, so a single slip is forgotten after a while. */
const STRIKE_MEMORY = "90 days";

export type StrikeSource = "filter" | "report" | "admin";
export type ReportResolution = "dismissed" | "strike" | "ban";

/** What a strike led to: 1 = warning, 2 = 1 h mute, 3 = 24 h mute, 4+ = 24 h mute and ban review by the admin. */
export interface StrikeResult {
  strikes: number;
  step: "warning" | "mute_1h" | "mute_24h" | "review";
  mutedUntil: string | null;
}

/** The user may not send anything right now. */
export class MutedError extends Error {
  constructor(readonly mutedUntil: string) {
    super("User is muted");
  }
}

/** Only the admin may do this. */
export class NotAdminError extends Error {}

/** The filter stopped the message; it was not delivered and counts as a strike. */
export class MessageBlockedError extends Error {
  constructor(readonly strike: StrikeResult) {
    super("Message blocked");
  }
}

export interface ReportedCase {
  userId: string;
  username: string;
  openReports: number;
  strikes: number;
  mutedUntil: string | null;
  bannedAt: string | null;
  reports: Array<{
    id: string;
    reporterName: string;
    reason: string;
    details: string | null;
    context: string | null;
    createdAt: string;
  }>;
}

export function muteDurationForStrikes(strikes: number): number {
  if (strikes <= 1) return 0;
  return strikes === 2 ? 60 : 24 * 60;
}

/** Throws MutedError while the user is muted (banned users never get this far). */
export function assertNotMuted(user: Pick<AuthenticatedUser, "mutedUntil">, now = new Date()): void {
  if (user.mutedUntil && new Date(user.mutedUntil) > now) throw new MutedError(user.mutedUntil);
}

export class ModerationService {
  private readonly adminEmails: Set<string>;

  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus,
    adminEmails = process.env.ADMIN_EMAILS ?? "",
    private readonly filter: Pick<MessageFilter, "check"> = new MessageFilter()
  ) {
    this.adminEmails = new Set(adminEmails.split(",").map((email) => email.trim().toLowerCase()).filter(Boolean));
  }

  /** Lower-case admin addresses from ADMIN_EMAILS. */
  get adminEmailList(): string[] {
    return [...this.adminEmails];
  }

  isAdmin(user: Pick<AuthenticatedUser, "email">): boolean {
    return this.adminEmails.has(user.email.toLowerCase());
  }

  /** For sending routes: rejects muted users before anything is delivered. */
  async assertCanSend(accessToken: string): Promise<AuthenticatedUser> {
    const user = await this.auth.getProfile(accessToken);
    assertNotMuted(user);
    return user;
  }

  /**
   * For text messages: rejects muted users, then runs the filter. A blocked message is not
   * delivered and gives the sender a strike.
   */
  async checkMessage(accessToken: string, text: string): Promise<void> {
    const user = await this.assertCanSend(accessToken);
    const result = await this.filter.check(text);
    if (result.blocked) throw new MessageBlockedError(await this.addStrike(user.id, "filter", result.reason));
  }

  /**
   * Radio messages are delivered live; the sender's phone transcribes them afterwards (on the
   * device) and sends only the text here. A hit counts as a strike and leaves a short snippet as a
   * report for the admin; nothing else (no audio, no clean transcripts) is stored.
   */
  async checkRadioTranscript(accessToken: string, transcript: string): Promise<StrikeResult | null> {
    const user = await this.auth.getProfile(accessToken);
    const text = transcript.trim().slice(0, 500);
    if (!text) return null;
    const result = await this.filter.check(text);
    if (!result.blocked) return null;
    await this.pool.query(
      `INSERT INTO user_reports (reporter_user_id, reported_user_id, reason, details, context)
       VALUES (NULL, $1, 'inappropriate', $2, 'radio')`,
      [user.id, `Automatisch (${result.reason ?? "Filter"}): „${text.slice(0, 160)}“`.slice(0, 500)]
    );
    return this.addStrike(user.id, "filter", `Funk: ${result.reason ?? "Filter"}`);
  }

  /** Adds a strike and mutes according to the steps; tells the user live. */
  async addStrike(userId: string, source: StrikeSource, reason: string | null): Promise<StrikeResult> {
    await this.pool.query(
      "INSERT INTO user_strikes (user_id, source, reason) VALUES ($1, $2, $3)",
      [userId, source, reason?.slice(0, 200) ?? null]
    );
    const counted = await this.pool.query<{ count: number }>(
      `SELECT count(*)::int AS count FROM user_strikes WHERE user_id = $1 AND created_at > now() - interval '${STRIKE_MEMORY}'`,
      [userId]
    );
    const strikes = counted.rows[0]?.count ?? 1;
    const minutes = muteDurationForStrikes(strikes);
    let mutedUntil: string | null = null;
    if (minutes > 0) {
      const updated = await this.pool.query<{ muted_until: Date }>(
        `UPDATE users SET muted_until = GREATEST(COALESCE(muted_until, now()), now() + make_interval(mins => $2))
         WHERE id = $1 RETURNING muted_until`,
        [userId, minutes]
      );
      mutedUntil = updated.rows[0]?.muted_until.toISOString() ?? null;
    }
    const step: StrikeResult["step"] = strikes <= 1 ? "warning" : strikes === 2 ? "mute_1h" : strikes === 3 ? "mute_24h" : "review";
    const result = { strikes, step, mutedUntil };
    this.realtimeEvents?.publishModerationNotice({ userId, ...result });
    return result;
  }

  /** Open reports grouped by reported user, newest first. Admin only. */
  async listOpenCases(accessToken: string): Promise<ReportedCase[]> {
    await this.requireAdmin(accessToken);
    const result = await this.pool.query<{
      id: string; reported_user_id: string; username: string; reporter_name: string; reason: string;
      details: string | null; context: string | null; created_at: Date; muted_until: Date | null;
      banned_at: Date | null; strikes: number;
    }>(
      `SELECT r.id, r.reported_user_id, p.username, COALESCE(rp.username, 'Funk-Filter') AS reporter_name, r.reason, r.details, r.context,
              r.created_at, u.muted_until, u.banned_at,
              (SELECT count(*)::int FROM user_strikes s
               WHERE s.user_id = r.reported_user_id AND s.created_at > now() - interval '${STRIKE_MEMORY}') AS strikes
       FROM user_reports r
       JOIN users u ON u.id = r.reported_user_id
       JOIN profiles p ON p.user_id = r.reported_user_id
       LEFT JOIN profiles rp ON rp.user_id = r.reporter_user_id
       WHERE r.resolved_at IS NULL
       ORDER BY r.created_at DESC
       LIMIT 200`
    );
    const cases = new Map<string, ReportedCase>();
    for (const row of result.rows) {
      const entry = cases.get(row.reported_user_id) ?? {
        userId: row.reported_user_id,
        username: row.username,
        openReports: 0,
        strikes: row.strikes,
        mutedUntil: row.muted_until?.toISOString() ?? null,
        bannedAt: row.banned_at?.toISOString() ?? null,
        reports: []
      };
      entry.openReports++;
      entry.reports.push({
        id: row.id,
        reporterName: row.reporter_name,
        reason: row.reason,
        details: row.details,
        context: row.context,
        createdAt: row.created_at.toISOString()
      });
      cases.set(row.reported_user_id, entry);
    }
    return [...cases.values()];
  }

  /**
   * Closes all open reports about a user: "dismissed" (nothing happens), "strike" (next step)
   * or "ban" (the account is locked; its sessions stop working).
   */
  async resolveCase(accessToken: string, userId: string, resolution: ReportResolution): Promise<StrikeResult | null> {
    const admin = await this.requireAdmin(accessToken);
    await this.pool.query(
      "UPDATE user_reports SET resolved_at = now(), resolution = $2 WHERE reported_user_id = $1 AND resolved_at IS NULL",
      [userId, resolution]
    );
    if (resolution === "strike") return this.addStrike(userId, "report", `Bestätigt von ${admin.username}`);
    if (resolution === "ban") {
      await this.pool.query("UPDATE users SET banned_at = now() WHERE id = $1", [userId]);
      await this.pool.query("UPDATE auth_sessions SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL", [userId]);
    }
    return null;
  }

  async unban(accessToken: string, userId: string): Promise<void> {
    await this.requireAdmin(accessToken);
    await this.pool.query("UPDATE users SET banned_at = NULL, muted_until = NULL WHERE id = $1", [userId]);
  }

  private async requireAdmin(accessToken: string): Promise<AuthenticatedUser> {
    const user = await this.auth.getProfile(accessToken);
    if (!this.isAdmin(user)) throw new NotAdminError("Admin only");
    return user;
  }
}
