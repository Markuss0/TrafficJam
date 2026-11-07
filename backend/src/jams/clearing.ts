/** Faster than this a driver has left the jam behind. */
export const CLEARING_SPEED_KMH = 30;
/** Without new signs the "Stau löst sich auf" note goes away again after this time. */
export const CLEARING_RESET_AFTER = "10 minutes";

/** The jam is clearing when at least half of the drivers known in it are moving again. */
export function isJamClearing(speedsKmh: readonly number[]): boolean {
  const fast = speedsKmh.filter((speed) => speed > CLEARING_SPEED_KMH).length;
  return fast > 0 && fast * 2 >= speedsKmh.length;
}
