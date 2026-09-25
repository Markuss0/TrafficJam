import type { Pool } from "pg";

const CLEANUP_INTERVAL_MILLISECONDS = 5 * 60 * 1_000;

export class LocationCleanupJob {
  private timer: NodeJS.Timeout | undefined;
  private running = false;

  constructor(
    private readonly database: Pick<Pool, "query">,
    private readonly intervalMilliseconds = CLEANUP_INTERVAL_MILLISECONDS
  ) {}

  start(): void {
    if (this.timer) return;
    void this.runSafely();
    this.timer = setInterval(() => void this.runSafely(), this.intervalMilliseconds);
    this.timer.unref();
  }

  stop(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = undefined;
  }

  async runNow(): Promise<boolean> {
    if (this.running) return false;
    this.running = true;
    try {
      await this.database.query(
        `DELETE FROM current_driver_locations
         WHERE updated_at < now() - interval '15 minutes'`
      );
      return true;
    } finally {
      this.running = false;
    }
  }

  private async runSafely(): Promise<void> {
    try {
      await this.runNow();
    } catch (error) {
      console.error("Location cleanup failed", error);
    }
  }
}
