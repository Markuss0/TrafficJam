const DETECTION_INTERVAL_MILLISECONDS = 30_000;

/** Runs the jam detection periodically; overlapping runs are skipped. */
export class JamDetectionJob {
  private timer: NodeJS.Timeout | undefined;
  private running = false;

  constructor(
    private readonly jams: { runDetection(): Promise<void> },
    private readonly intervalMilliseconds = DETECTION_INTERVAL_MILLISECONDS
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

  private async runSafely(): Promise<void> {
    if (this.running) return;
    this.running = true;
    try {
      await this.jams.runDetection();
    } catch (error) {
      console.error("Jam detection failed", error);
    } finally {
      this.running = false;
    }
  }
}
