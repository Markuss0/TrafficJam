import { distanceMeters } from "./cluster.js";

/** A driver can open at most one new jam group by report in this time. */
export const REPORT_GROUP_INTERVAL = "15 minutes";
/** Reported jams look for drivers this far around. */
export const REPORT_INVITE_RADIUS_METERS = 2_000;
const MAX_BEARING_DIFFERENCE = 60;
/** Without a known direction a driver only counts when practically at the place. */
const AT_THE_PLACE_METERS = 300;

interface Position {
  latitude: number;
  longitude: number;
}

export function angleDifference(a: number, b: number): number {
  const difference = Math.abs(a - b) % 360;
  return difference > 180 ? 360 - difference : difference;
}

/** Compass direction from one position to another, 0 to 360 degrees. */
export function bearingBetween(from: Position, to: Position): number {
  const radians = Math.PI / 180;
  const fromLatitude = from.latitude * radians;
  const toLatitude = to.latitude * radians;
  const dLongitude = (to.longitude - from.longitude) * radians;
  const y = Math.sin(dLongitude) * Math.cos(toLatitude);
  const x = Math.cos(fromLatitude) * Math.sin(toLatitude) - Math.sin(fromLatitude) * Math.cos(toLatitude) * Math.cos(dLongitude);
  return (Math.atan2(y, x) / radians + 360) % 360;
}

/**
 * Who gets an invitation to a reported jam: drivers going the same way who are slow around it or
 * are driving towards it. Oncoming traffic and drivers already past it are left out.
 */
export function isReportInviteCandidate(
  jam: Position & { bearingDegrees: number | null },
  driver: Position & { bearingDegrees: number | null; slow: boolean }
): boolean {
  const distance = distanceMeters(driver, jam);
  if (distance > REPORT_INVITE_RADIUS_METERS) return false;
  if (jam.bearingDegrees !== null && driver.bearingDegrees !== null &&
    angleDifference(jam.bearingDegrees, driver.bearingDegrees) > MAX_BEARING_DIFFERENCE) {
    return false;
  }
  if (distance <= AT_THE_PLACE_METERS || driver.slow) return true;
  return driver.bearingDegrees !== null &&
    angleDifference(driver.bearingDegrees, bearingBetween(driver, jam)) <= MAX_BEARING_DIFFERENCE;
}
