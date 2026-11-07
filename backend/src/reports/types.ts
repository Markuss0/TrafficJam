import type { ReportInput } from "../chat/types.js";
import type { DriverStats } from "./points.js";

export const TRAFFIC_REPORT_TYPES = ["accident", "hazard", "roadworks", "police", "jam", "other"] as const;
export type TrafficReportType = (typeof TRAFFIC_REPORT_TYPES)[number];
export type TrafficReportVote = "still_there" | "gone";

/** How long a report stays without confirmations; each "Noch da" starts this time again. */
export const REPORT_LIFETIME_MINUTES: Record<TrafficReportType, number> = {
  accident: 60,
  hazard: 45,
  roadworks: 120,
  police: 30,
  jam: 30,
  other: 45
};

export const REPORT_LABELS: Record<TrafficReportType, string> = {
  accident: "Unfall",
  hazard: "Hindernis",
  roadworks: "Baustelle",
  police: "Polizei",
  jam: "Stau",
  other: "Sonstiges"
};

export const MAX_REPORT_TEXT_LENGTH = 140;

export function isTrafficReportType(value: unknown): value is TrafficReportType {
  return typeof value === "string" && (TRAFFIC_REPORT_TYPES as readonly string[]).includes(value);
}

export interface TrafficReport {
  id: string;
  type: TrafficReportType;
  /** Coarse (about 100 m) position. */
  latitude: number;
  longitude: number;
  /** Direction of travel of the reporter, rounded to 10°, null when unknown. */
  bearingDegrees: number | null;
  text: string | null;
  hasPhoto: boolean;
  reporterUsername: string;
  mine: boolean;
  createdAt: string;
  expiresAt: string;
  /** Approximate distance from the reading driver, null without a current position. */
  distanceMeters: number | null;
  /** True when the report was made in the reader's direction of travel (or a direction is unknown). */
  sameDirection: boolean;
  confirmations: number;
  goneVotes: number;
  myVote: TrafficReportVote | null;
}

/** A report may be placed on the map at most this far from the reporter. */
export const MAX_REPORT_PLACEMENT_METERS = 2_000;

export interface CreateTrafficReportInput {
  type: TrafficReportType;
  text: string | null;
  /** Chosen place on the map; without it the reporter's own position is used. */
  position?: { latitude: number; longitude: number };
}

export interface VoiceReportInput {
  /** The driver's spoken answers of one report, oldest first (recognised on the phone). */
  turns: string[];
  position?: { latitude: number; longitude: number };
}

export type VoiceReportResult =
  | { status: "created"; report: TrafficReport; language: string | null; source: "ai" | "keywords" }
  /** Nothing stored; the app reads `question` out (or its own default question) and listens again. */
  | { status: "unclear"; question: string | null; language: string | null };

export interface TrafficReportOperations {
  /** Points and badges of a driver; userId null means the asking driver. */
  getDriverStats(accessToken: string, userId: string | null): Promise<DriverStats>;
  createReport(accessToken: string, input: CreateTrafficReportInput): Promise<TrafficReport>;
  /** Turns a spoken sentence into a report type (AI or keywords) and stores it like a normal report. */
  createVoiceReport(accessToken: string, input: VoiceReportInput): Promise<VoiceReportResult>;
  /** Adds or replaces the photo of an own, fresh report (JPEG, already resized by the app). */
  attachPhoto(accessToken: string, reportId: string, jpeg: Buffer): Promise<TrafficReport>;
  listReports(accessToken: string): Promise<TrafficReport[]>;
  getPhoto(accessToken: string, reportId: string): Promise<Buffer | null>;
  /** Returns the updated report, or null when "Weg" votes removed it. */
  vote(accessToken: string, reportId: string, vote: TrafficReportVote): Promise<TrafficReport | null>;
  deleteReport(accessToken: string, reportId: string): Promise<void>;
  reportAbuse(
    accessToken: string,
    reportId: string,
    input: Pick<ReportInput, "reason" | "details">
  ): Promise<{ id: string }>;
}

/** Reporting needs a current position of the reporter. */
export class LocationRequiredError extends Error {}

/** The chosen place is further than MAX_REPORT_PLACEMENT_METERS from the reporter. */
export class ReportTooFarError extends Error {}

/** The uploaded file is not a usable JPEG. */
export class InvalidPhotoError extends Error {}
