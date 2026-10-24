import type { Pool } from "pg";
import type { VoiceStore } from "./store.js";

const CLEANUP_INTERVAL_MILLISECONDS = 60 * 60 * 1_000;
const RETENTION = "30 days";

/**
 * Deletes voice messages older than 30 days and audio files whose message is gone
 * (e.g. after a chat or account was deleted).
 */
export class VoiceCleanupJob {
  private timer: NodeJS.Timeout | undefined;

  constructor(private readonly pool: Pick<Pool, "query">, private readonly store: VoiceStore) {}

  start(): void {
    if (this.timer) return;
    void this.runSafely();
    this.timer = setInterval(() => void this.runSafely(), CLEANUP_INTERVAL_MILLISECONDS);
    this.timer.unref();
  }

  stop(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = undefined;
  }

  async runNow(): Promise<void> {
    for (const table of ["messages", "jam_group_messages"]) {
      await this.pool.query(
        `DELETE FROM ${table} WHERE kind = 'voice' AND created_at < now() - interval '${RETENTION}'`
      );
    }
    const used = await this.pool.query<{ voice_file: string }>(
      `SELECT voice_file FROM messages WHERE voice_file IS NOT NULL
       UNION SELECT voice_file FROM jam_group_messages WHERE voice_file IS NOT NULL`
    );
    const keep = new Set(used.rows.map((row) => row.voice_file));
    for (const file of await this.store.listOlderThan(10 * 60 * 1_000)) {
      if (!keep.has(file)) await this.store.remove(file);
    }
  }

  private async runSafely(): Promise<void> {
    try {
      await this.runNow();
    } catch (error) {
      console.error("Voice cleanup failed", error);
    }
  }
}
