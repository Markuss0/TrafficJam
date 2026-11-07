/**
 * Points for traffic reports that other drivers confirm with "Noch da". The limits stop spam and
 * two friends confirming each other: a report earns at most 3 points, one voter gives the same
 * reporter at most 2 points a day, a reporter earns at most 20 points a day.
 */
export const MAX_POINTS_PER_REPORT = 3;
export const MAX_POINTS_PER_VOTER_PER_DAY = 2;
export const MAX_POINTS_PER_DAY = 20;

export type DriverBadge = "first_report" | "ten_reports" | "jam_pro";

export interface DriverStats {
  points: number;
  confirmedReports: number;
  badges: DriverBadge[];
}

const TEN_REPORTS = 10;
const JAM_PRO_REPORTS = 25;

export function badgesFor(confirmedReports: number, confirmedJamReports: number): DriverBadge[] {
  const badges: DriverBadge[] = [];
  if (confirmedReports >= 1) badges.push("first_report");
  if (confirmedReports >= TEN_REPORTS) badges.push("ten_reports");
  if (confirmedJamReports >= JAM_PRO_REPORTS) badges.push("jam_pro");
  return badges;
}
