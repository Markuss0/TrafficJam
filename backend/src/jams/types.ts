import type { ChatUser } from "../chat/types.js";
import type { JamTrend } from "./estimates.js";

export type JamMembership = "member" | "left" | "none";

export interface JamGroupSummary {
  id: string;
  name: string;
  /** Coarse (about 100 m) center and line along the jam. */
  centerLatitude: number;
  centerLongitude: number;
  path: Array<[number, number]>;
  /** Drivers who joined the group (detected drivers without an answer do not count). */
  memberCount: number;
  lengthMeters: number;
  averageSpeedKmh: number;
  /** Estimates (see estimates.ts): lanes (2 when unknown), all cars, minutes to the end, trend. */
  lanes: number;
  /** From OpenStreetMap: road number or name ("A2") and the nearest town; null while unknown. */
  road: string | null;
  placeName: string | null;
  estimatedCars: number;
  minutesToEnd: number;
  trend: JamTrend;
  startedAt: string;
  /** Set once the jam is over: the group (with its messages) is deleted at this time. */
  closesAt: string | null;
  /** Approximate distance from the requesting driver, null without a current position. */
  distanceMeters: number | null;
  membership: JamMembership;
  /** The driver is in this jam and has an open invitation to the group. */
  invited: boolean;
  /** Direction the jam is heading, null when unknown. */
  bearingDegrees: number | null;
  /** "Stau löst sich auf": a member said so or drivers are getting faster. */
  clearing: boolean;
  /** Messages from others since the member last opened the chat (0 for non-members). */
  unreadCount: number;
  /** Visible members (blocked users removed). */
  members: ChatUser[];
}

export interface JamMessage {
  id: string;
  groupId: string;
  senderUserId: string;
  senderUsername: string;
  body: string;
  kind: "text" | "system" | "voice";
  voiceDurationMs: number | null;
  /** System messages: code and arguments so the app can show them in its own language. */
  systemCode?: string | null;
  systemArgs?: Record<string, string> | null;
  createdAt: string;
  /** Approximate distance between sender and reader, filled per reader. */
  senderDistanceMeters: number | null;
}

export interface JamMessagePage {
  messages: JamMessage[];
  nextBefore: string | null;
}

export interface JamOperations {
  listJamGroups(accessToken: string): Promise<JamGroupSummary[]>;
  getJamGroup(accessToken: string, groupId: string): Promise<JamGroupSummary>;
  joinJamGroup(accessToken: string, groupId: string): Promise<JamGroupSummary>;
  leaveJamGroup(accessToken: string, groupId: string): Promise<void>;
  /** "Nein danke": no further invitation to this jam. */
  declineJamInvite(accessToken: string, groupId: string): Promise<void>;
  /** "Es geht wieder": announced in the group once per member. */
  reportClearing(accessToken: string, groupId: string): Promise<JamGroupSummary>;
  getJamMessages(accessToken: string, groupId: string, options: { before?: string; limit: number }): Promise<JamMessagePage>;
  sendJamMessage(accessToken: string, groupId: string, body: string): Promise<JamMessage>;
  markJamGroupRead(accessToken: string, groupId: string): Promise<void>;
  sendJamVoiceMessage(accessToken: string, groupId: string, audio: Buffer, durationMs: number): Promise<JamMessage>;
  /** Audio of a voice message in a group the user belongs to, or null. */
  getJamVoice(accessToken: string, messageId: string): Promise<Buffer | null>;
  placeBet(accessToken: string, groupId: string, minutes: number): Promise<JamBetsView>;
  listBets(accessToken: string, groupId: string): Promise<JamBetsView>;
  /** Stadt-Land-Fluss: the latest round of the group, or null. */
  getSlfRound(accessToken: string, groupId: string): Promise<SlfRoundView | null>;
  startSlfRound(accessToken: string, groupId: string): Promise<SlfRoundView | null>;
  answerSlfRound(accessToken: string, groupId: string, answers: Record<string, unknown>): Promise<SlfRoundView | null>;
}

/** The user is not (or no longer) a member of this jam group. */
export class NotJamMemberError extends Error {}

export interface JamBetsView {
  /** False once the jam is over (no more guesses). */
  open: boolean;
  ownMinutes: number | null;
  bets: Array<{ username: string; minutes: number; createdAt: string }>;
}

/** Guessing is closed: the jam is over. */
export class JamBetClosedError extends Error {}

export interface SlfRoundView {
  id: string;
  letter: string;
  open: boolean;
  secondsLeft: number;
  /** The asking member has already answered. */
  answered: boolean;
  answeredCount: number;
  memberCount: number;
  /** Empty until the round is over, then best first. */
  results: Array<{ username: string; city: string | null; country: string | null; river: string | null; points: number }>;
}

/** A round is already open, or the round to answer is over. */
export class JamSlfStateError extends Error {}
