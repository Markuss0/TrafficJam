import type { Pool } from "pg";
import type { ReportPhotoStore } from "./photo-store.js";

const CLEANUP_INTERVAL_MILLISECONDS = 15 * 60 * 1_000;
/** Expired reports are kept this long (e.g. for abuse reports), then deleted with their photo. */
const KEEP_AFTER_EXPIRY = "24 hours";

export class TrafficReportCleanupJob {
  private timer: NodeJS.Timeout | undefined;

  constructor(private readonly pool: Pick<Pool, "query">, private readonly store: ReportPhotoStore) {}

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
    await this.pool.query(`DELETE FROM traffic_reports WHERE expires_at < now() - interval '${KEEP_AFTER_EXPIRY}'`);
    const used = await this.pool.query<{ photo_file: string }>(
      "SELECT photo_file FROM traffic_reports WHERE photo_file IS NOT NULL"
    );
    const keep = new Set(used.rows.map((row) => row.photo_file));
    for (const file of await this.store.listOlderThan(10 * 60 * 1_000)) {
      if (!keep.has(file)) await this.store.remove(file);
    }
  }

  private async runSafely(): Promise<void> {
    try {
      await this.runNow();
    } catch (error) {
      console.error("Traffic report cleanup failed", error);
    }
  }
}
