/** Below this many ratings there is no percentage and no badge, only "Neu dabei / wenige Bewertungen". */
export const MIN_RATINGS = 10;
const TRUSTED_SHARE = 0.9;
const WARNING_SHARE = 0.5;
export const MAX_RATINGS_PER_DAY = 10;
export const RATING_REASONS = ["unfriendly", "spam", "false_reports", "harassment", "other"] as const;
export type RatingReason = (typeof RATING_REASONS)[number];
export type RatingBadge = "trusted" | "warning";

export function isRatingReason(value: unknown): value is RatingReason {
  return typeof value === "string" && (RATING_REASONS as readonly string[]).includes(value);
}

/** Share of thumbs up in whole percent, null while there are too few ratings. */
export function positiveShare(up: number, total: number): number | null {
  return total >= MIN_RATINGS ? Math.round((up / total) * 100) : null;
}

/** A banned driver loses the "trusted" badge; the warning still shows. */
export function ratingBadge(up: number, total: number, banned: boolean): RatingBadge | null {
  if (total < MIN_RATINGS) return null;
  const share = up / total;
  if (share >= TRUSTED_SHARE && !banned) return "trusted";
  if (share < WARNING_SHARE) return "warning";
  return null;
}

export const MIN_COMMENT = 10;
export const MAX_COMMENT = 200;

/** Trimmed comment with single spaces, or null when it is too short or too long. */
export function cleanComment(value: unknown): string | null {
  if (typeof value !== "string") return null;
  const text = value.trim().replace(/\s+/g, " ");
  const length = [...text].length;
  return length >= MIN_COMMENT && length <= MAX_COMMENT ? text : null;
}

/** "aaaaaaaaaa", "asdfasdfasdf", "..........": too few different characters or one character dominates. */
export function isPointlessComment(comment: string): boolean {
  const chars = [...comment.toLowerCase().replace(/[\s\p{P}]/gu, "")];
  if (chars.length < 5) return true;
  const counts = new Map<string, number>();
  for (const char of chars) counts.set(char, (counts.get(char) ?? 0) + 1);
  const most = Math.max(...counts.values());
  return counts.size < 5 || most / chars.length > 0.5 || /(.)\1{4,}/u.test(chars.join(""));
}

export type ReviewFlag = "revenge" | "serial" | "little_contact" | "new_accounts" | "pointless_comment";

/** Facts about one thumbs down, collected by the service; only numbers, never chat content. */
export interface ReviewFacts {
  /** 1 or -1; the contact signs only matter for a thumbs down. */
  value: number;
  comment: string;
  /** The rated driver reported the rater shortly before. */
  reportedRaterBefore: boolean;
  /** Thumbs down the rater gave to different drivers in the last 7 days. */
  raterDownsLastWeek: number;
  messages: number;
  sharedGroups: number;
  games: number;
  /** Thumbs down from new accounts on the same driver within 2 days of this one. */
  newAccountDownsNearby: number;
}

const SERIAL_DOWNS = 5;
const LITTLE_CONTACT_MESSAGES = 3;
const NEW_ACCOUNT_DOWNS = 2;

export function reviewFlags(facts: ReviewFacts): ReviewFlag[] {
  const flags: ReviewFlag[] = [];
  if (isPointlessComment(facts.comment)) flags.push("pointless_comment");
  if (facts.value !== -1) return flags;
  if (facts.reportedRaterBefore) flags.push("revenge");
  if (facts.raterDownsLastWeek >= SERIAL_DOWNS) flags.push("serial");
  if (facts.messages < LITTLE_CONTACT_MESSAGES && facts.sharedGroups === 0 && facts.games === 0) flags.push("little_contact");
  if (facts.newAccountDownsNearby >= NEW_ACCOUNT_DOWNS) flags.push("new_accounts");
  return flags;
}
