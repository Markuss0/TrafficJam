/**
 * Rough numbers about a jam from our own data: only estimates, the app always shows them with "ca.".
 */

/** Space per car in a queue (car length plus gap), per lane. */
export const METERS_PER_CAR = 7.5;
/** Used when the road's lane count is unknown (OpenStreetMap). */
export const DEFAULT_LANES = 2;
/** Below this the jam is treated as crawling at this speed, so the time stays finite. */
const MIN_SPEED_KMH = 3;
/** Longer waits are shown as "more than three hours" by the app. */
export const MAX_MINUTES_TO_END = 180;
/** A change smaller than this (in metres) counts as steady. */
const TREND_THRESHOLD_METERS = 200;

export type JamTrend = "growing" | "shrinking" | "steady";

export interface JamEstimate {
  lanes: number;
  estimatedCars: number;
  minutesToEnd: number;
  trend: JamTrend;
}

export function estimateJam(input: {
  lengthMeters: number;
  averageSpeedKmh: number;
  memberCount: number;
  lanes: number | null;
  /** Length some minutes ago, null when not known yet. */
  earlierLengthMeters: number | null;
}): JamEstimate {
  const lanes = input.lanes && input.lanes > 0 ? Math.min(input.lanes, 8) : DEFAULT_LANES;
  const length = Math.max(input.lengthMeters, 0);
  const estimatedCars = Math.max(Math.round((length * lanes) / METERS_PER_CAR), input.memberCount);
  const speed = Math.max(input.averageSpeedKmh, MIN_SPEED_KMH);
  const minutesToEnd = Math.min(Math.ceil((length / 1000 / speed) * 60), MAX_MINUTES_TO_END);
  return { lanes, estimatedCars, minutesToEnd, trend: jamTrend(length, input.earlierLengthMeters) };
}

export function jamTrend(lengthMeters: number, earlierLengthMeters: number | null): JamTrend {
  if (earlierLengthMeters === null) return "steady";
  const change = lengthMeters - earlierLengthMeters;
  if (change >= TREND_THRESHOLD_METERS) return "growing";
  if (change <= -TREND_THRESHOLD_METERS) return "shrinking";
  return "steady";
}
