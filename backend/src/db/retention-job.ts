import type { Pool } from "pg";

const RUN_INTERVAL_MILLISECONDS = 24 * 60 * 60 * 1_000;
/** Private chats, requests and their games are deleted this long after the last activity. */
export const CHAT_RETENTION = "12 months";
/** Reports about users and strikes are deleted this long after they were created (strikes count only 90 days). */
export const MODERATION_RETENTION = "12 months";

/**
 * Daily clean-up of old data (privacy policy): 1:1 chats with messages and games 12 months after the
 * last message, requests 12 months after they were sent, user reports and strikes 12 months after
 * they were created. Voice files of deleted messages are removed by the voice clean-up job.
 */
export class RetentionJob {
  private timer: NodeJS.Timeout | undefined;

  constructor(private readonly pool: Pick<Pool, "query">) {}

  start(): void {
    if (this.timer) return;
    void this.runSafely();
    this.timer = setInterval(() => void this.runSafely(), RUN_INTERVAL_MILLISECONDS);
    this.timer.unref();
  }

  stop(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = undefined;
  }

  /** Returns how many rows were deleted per kind. */
  async runNow(): Promise<{ conversations: number; requests: number; reports: number; strikes: number }> {
    // Messages, games and read marks go with their conversation (ON DELETE CASCADE).
    const conversations = await this.pool.query(
      `DELETE FROM conversations
       WHERE COALESCE(last_message_at, created_at) < now() - interval '${CHAT_RETENTION}'`
    );
    const requests = await this.pool.query(
      `DELETE FROM message_requests WHERE created_at < now() - interval '${CHAT_RETENTION}'`
    );
    const reports = await this.pool.query(
      `DELETE FROM user_reports WHERE created_at < now() - interval '${MODERATION_RETENTION}'`
    );
    const strikes = await this.pool.query(
      `DELETE FROM user_strikes WHERE created_at < now() - interval '${MODERATION_RETENTION}'`
    );
    return {
      conversations: conversations.rowCount ?? 0,
      requests: requests.rowCount ?? 0,
      reports: reports.rowCount ?? 0,
      strikes: strikes.rowCount ?? 0
    };
  }

  private async runSafely(): Promise<void> {
    try {
      await this.runNow();
    } catch (error) {
      console.error("Retention clean-up failed", error);
    }
  }
}
