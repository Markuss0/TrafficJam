/** A jam counts as over when its group had too few slow members for this long. */
export const JAM_ENDED_AFTER_MINUTES = 3;
/** After a jam is over, its group stays open this long (env JAM_GROUP_CLOSE_HOURS). */
export const DEFAULT_CLOSE_AFTER_HOURS = 10;

/** SQL condition: the jam of group `g` is still going on (or only missed briefly). */
export const JAM_ACTIVE_SQL =
  `(g.below_threshold_since IS NULL OR g.below_threshold_since > now() - interval '${JAM_ENDED_AFTER_MINUTES} minutes')`;

export function loadJamGroupCloseHours(environment: NodeJS.ProcessEnv = process.env): number {
  const raw = environment.JAM_GROUP_CLOSE_HOURS?.trim();
  if (!raw) return DEFAULT_CLOSE_AFTER_HOURS;
  const hours = Number(raw);
  if (!Number.isFinite(hours) || hours <= 0) throw new Error("JAM_GROUP_CLOSE_HOURS must be a positive number");
  return hours;
}

/**
 * When the group of an ended jam is closed, or null while the jam is still going on.
 * `belowThresholdSince` is the moment the jam was first missing from the detection.
 */
export function jamGroupClosesAt(belowThresholdSince: Date | null, closeAfterHours: number, now = new Date()): Date | null {
  if (!belowThresholdSince) return null;
  if (now.getTime() - belowThresholdSince.getTime() < JAM_ENDED_AFTER_MINUTES * 60_000) return null;
  return new Date(belowThresholdSince.getTime() + closeAfterHours * 3_600_000);
}
