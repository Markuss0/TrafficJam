import type { Pool } from "pg";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { NotFoundError } from "../chat/types.js";
import { NotAdminError } from "../moderation/service.js";
import {
  cleanComment,
  MAX_RATINGS_PER_DAY,
  positiveShare,
  type RatingBadge,
  type RatingReason,
  ratingBadge,
  reviewFlags,
  type ReviewFlag
} from "./rules.js";

export interface RatingSummary {
  up: number;
  down: number;
  /** Whole percent of thumbs up, null below the minimum number of ratings. */
  percent: number | null;
  memberSince: string;
  badge: RatingBadge | null;
  /** The asking driver's own rating of this driver. */
  myRating: 1 | -1 | null;
  canRate: boolean;
}

export interface ReceivedDownRating {
  id: string;
  createdAt: string;
  disputed: boolean;
}

export interface RatingForReview {
  id: string;
  raterName: string;
  ratedName: string;
  value: 1 | -1;
  reason: RatingReason | null;
  comment: string;
  createdAt: string;
  disputed: boolean;
  messages: number;
  sharedGroups: number;
  games: number;
  flags: ReviewFlag[];
}

/** Rating is only possible after a chat, a game or a shared jam group. */
export class RatingNotAllowedError extends Error {}
/** The comment is missing, shorter than 10 or longer than 200 characters. */
export class InvalidRatingCommentError extends Error {}
/** Too many ratings given today. */
export class RatingLimitError extends Error {}

/** Accounts younger than this give ratings that do not count. */
const NEW_ACCOUNT_AGE = "24 hours";

const COUNTS_SQL = `
  SELECT count(*) FILTER (WHERE r.value = 1)::int AS up, count(*) FILTER (WHERE r.value = -1)::int AS down
  FROM driver_ratings r JOIN users rater ON rater.id = r.rater_user_id
  WHERE r.rated_user_id = $1 AND rater.created_at <= now() - interval '${NEW_ACCOUNT_AGE}'`;

/** SQL for the rating badge of the driver in column `driverColumn`, for the map. */
export function ratingCountsSql(driverColumn: string): string {
  return `(SELECT json_build_object('up', count(*) FILTER (WHERE r.value = 1), 'total', count(*))
    FROM driver_ratings r JOIN users rater ON rater.id = r.rater_user_id
    WHERE r.rated_user_id = ${driverColumn} AND rater.created_at <= now() - interval '${NEW_ACCOUNT_AGE}')`;
}

export class RatingService {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: AuthOperations,
    private readonly isAdmin: (user: AuthenticatedUser) => boolean,
    /** Word list / AI check of the comment; throws (and gives a strike) like a chat message. */
    private readonly checkText: (accessToken: string, text: string) => Promise<void> = async () => {}
  ) {}

  async getSummary(accessToken: string, userId: string | null): Promise<RatingSummary> {
    const user = await this.auth.getProfile(accessToken);
    return this.summary(user.id, userId ?? user.id);
  }

  async rate(accessToken: string, userId: string, value: 1 | -1, reason: RatingReason | null, comment: unknown): Promise<RatingSummary> {
    const user = await this.auth.getProfile(accessToken);
    const text = cleanComment(comment);
    if (!text) throw new InvalidRatingCommentError("Comment needs 10 to 200 characters");
    if (!(await this.canRate(user.id, userId))) throw new RatingNotAllowedError("No contact with this driver");
    const today = await this.pool.query<{ count: number }>(
      `SELECT count(*)::int AS count FROM driver_ratings
       WHERE rater_user_id = $1 AND rated_user_id <> $2 AND updated_at > now() - interval '1 day'`,
      [user.id, userId]
    );
    if (today.rows[0]!.count >= MAX_RATINGS_PER_DAY) throw new RatingLimitError("Too many ratings today");
    await this.checkText(accessToken, text);
    await this.pool.query(
      `INSERT INTO driver_ratings (rater_user_id, rated_user_id, value, reason, comment) VALUES ($1, $2, $3, $4, $5)
       ON CONFLICT (rater_user_id, rated_user_id) DO UPDATE
       SET value = EXCLUDED.value, reason = EXCLUDED.reason, comment = EXCLUDED.comment,
           updated_at = now(), disputed_at = NULL, reviewed_at = NULL`,
      [user.id, userId, value, value === -1 ? reason : null, text]
    );
    return this.summary(user.id, userId);
  }

  async removeRating(accessToken: string, userId: string): Promise<RatingSummary> {
    const user = await this.auth.getProfile(accessToken);
    await this.pool.query("DELETE FROM driver_ratings WHERE rater_user_id = $1 AND rated_user_id = $2", [user.id, userId]);
    return this.summary(user.id, userId);
  }

  /** Thumbs down on the asking driver, without who gave them. */
  async listReceivedDowns(accessToken: string): Promise<ReceivedDownRating[]> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<{ id: string; updated_at: Date; disputed: boolean }>(
      `SELECT id, updated_at, disputed_at IS NOT NULL AS disputed FROM driver_ratings
       WHERE rated_user_id = $1 AND value = -1 ORDER BY updated_at DESC LIMIT 50`,
      [user.id]
    );
    return result.rows.map((row) => ({ id: row.id, createdAt: row.updated_at.toISOString(), disputed: row.disputed }));
  }

  async dispute(accessToken: string, ratingId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query(
      `UPDATE driver_ratings SET disputed_at = COALESCE(disputed_at, now()), reviewed_at = NULL
       WHERE id = $1 AND rated_user_id = $2 AND value = -1`,
      [ratingId, user.id]
    );
    if (!result.rowCount) throw new NotFoundError("Rating not found");
  }

  /** Disputed and suspicious ratings of the last 30 days that the admin has not kept yet. */
  async listForReview(accessToken: string): Promise<RatingForReview[]> {
    await this.requireAdmin(accessToken);
    const result = await this.pool.query<{
      id: string; rater_name: string; rated_name: string; value: 1 | -1; reason: RatingReason | null; comment: string; updated_at: Date; disputed: boolean;
      messages: number; shared_groups: number; games: number; reported_before: boolean; rater_downs: number; new_account_downs: number;
    }>(
      `SELECT r.id, COALESCE(rp.nickname, rp.username) AS rater_name, COALESCE(dp.nickname, dp.username) AS rated_name,
              r.value, r.reason, r.comment, r.updated_at, r.disputed_at IS NOT NULL AS disputed,
              (SELECT count(*)::int FROM messages m JOIN conversations c ON c.id = m.conversation_id
               WHERE c.user_low_id = LEAST(r.rater_user_id, r.rated_user_id) AND c.user_high_id = GREATEST(r.rater_user_id, r.rated_user_id)
                 AND m.kind <> 'system') AS messages,
              (SELECT count(*)::int FROM jam_group_members a JOIN jam_group_members b ON b.group_id = a.group_id
               WHERE a.user_id = r.rater_user_id AND b.user_id = r.rated_user_id) AS shared_groups,
              (SELECT count(*)::int FROM games g
               WHERE g.inviter_user_id IN (r.rater_user_id, r.rated_user_id) AND g.invitee_user_id IN (r.rater_user_id, r.rated_user_id)
                 AND g.status IN ('active', 'finished')) AS games,
              EXISTS (SELECT 1 FROM user_reports ur WHERE ur.reporter_user_id = r.rated_user_id AND ur.reported_user_id = r.rater_user_id
                        AND ur.created_at BETWEEN r.updated_at - interval '7 days' AND r.updated_at)
                OR EXISTS (SELECT 1 FROM user_blocks ub WHERE ub.blocker_user_id = r.rated_user_id AND ub.blocked_user_id = r.rater_user_id)
                AS reported_before,
              (SELECT count(DISTINCT other.rated_user_id)::int FROM driver_ratings other
               WHERE other.rater_user_id = r.rater_user_id AND other.value = -1 AND other.updated_at > now() - interval '7 days') AS rater_downs,
              (SELECT count(*)::int FROM driver_ratings other JOIN users newcomer ON newcomer.id = other.rater_user_id
               WHERE other.rated_user_id = r.rated_user_id AND other.value = -1
                 AND newcomer.created_at > other.updated_at - interval '7 days'
                 AND other.updated_at BETWEEN r.updated_at - interval '2 days' AND r.updated_at + interval '2 days') AS new_account_downs
       FROM driver_ratings r
       JOIN profiles rp ON rp.user_id = r.rater_user_id
       JOIN profiles dp ON dp.user_id = r.rated_user_id
       WHERE r.reviewed_at IS NULL AND r.updated_at > now() - interval '30 days'
       ORDER BY r.disputed_at IS NULL, r.updated_at DESC
       LIMIT 200`
    );
    return result.rows
      .map((row) => ({
        id: row.id,
        raterName: row.rater_name,
        ratedName: row.rated_name,
        value: row.value,
        reason: row.reason,
        comment: row.comment,
        createdAt: row.updated_at.toISOString(),
        disputed: row.disputed,
        messages: row.messages,
        sharedGroups: row.shared_groups,
        games: row.games,
        flags: reviewFlags({
          value: row.value,
          comment: row.comment,
          reportedRaterBefore: row.reported_before,
          raterDownsLastWeek: row.rater_downs,
          messages: row.messages,
          sharedGroups: row.shared_groups,
          games: row.games,
          newAccountDownsNearby: row.new_account_downs
        })
      }))
      .filter((rating) => rating.disputed || rating.flags.length > 0);
  }

  async resolveReview(accessToken: string, ratingId: string, keep: boolean): Promise<void> {
    await this.requireAdmin(accessToken);
    const result = keep
      ? await this.pool.query("UPDATE driver_ratings SET reviewed_at = now(), disputed_at = NULL WHERE id = $1", [ratingId])
      : await this.pool.query("DELETE FROM driver_ratings WHERE id = $1", [ratingId]);
    if (!result.rowCount) throw new NotFoundError("Rating not found");
  }

  private async requireAdmin(accessToken: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    if (!this.isAdmin(user)) throw new NotAdminError("Admin only");
  }

  /** After a chat, a game (always in a chat) or a shared jam group; never oneself or across a block. */
  private async canRate(raterId: string, ratedId: string): Promise<boolean> {
    if (raterId === ratedId) return false;
    const result = await this.pool.query<{ allowed: boolean }>(
      `SELECT NOT EXISTS (
                SELECT 1 FROM user_blocks b
                WHERE (b.blocker_user_id = $1 AND b.blocked_user_id = $2) OR (b.blocker_user_id = $2 AND b.blocked_user_id = $1)
              )
              AND (
                EXISTS (SELECT 1 FROM conversations c WHERE c.user_low_id = LEAST($1::uuid, $2::uuid) AND c.user_high_id = GREATEST($1::uuid, $2::uuid))
                OR EXISTS (SELECT 1 FROM jam_group_members a JOIN jam_group_members b ON b.group_id = a.group_id
                           WHERE a.user_id = $1 AND b.user_id = $2)
              ) AS allowed`,
      [raterId, ratedId]
    );
    return result.rows[0]?.allowed ?? false;
  }

  private async summary(viewerId: string, userId: string): Promise<RatingSummary> {
    const profile = await this.pool.query<{ created_at: Date; banned: boolean }>(
      "SELECT created_at, banned_at IS NOT NULL AS banned FROM users WHERE id = $1",
      [userId]
    );
    const driver = profile.rows[0];
    if (!driver) throw new NotFoundError("Driver not found");
    const counts = (await this.pool.query<{ up: number; down: number }>(COUNTS_SQL, [userId])).rows[0]!;
    const mine = await this.pool.query<{ value: 1 | -1 }>(
      "SELECT value FROM driver_ratings WHERE rater_user_id = $1 AND rated_user_id = $2",
      [viewerId, userId]
    );
    const total = counts.up + counts.down;
    return {
      up: counts.up,
      down: counts.down,
      percent: positiveShare(counts.up, total),
      memberSince: driver.created_at.toISOString(),
      badge: ratingBadge(counts.up, total, driver.banned),
      myRating: mine.rows[0]?.value ?? null,
      canRate: viewerId !== userId && (await this.canRate(viewerId, userId))
    };
  }
}
