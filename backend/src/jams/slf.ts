import { randomInt } from "node:crypto";
import { baseLetter, InvalidWordError } from "../games/words.js";
import { findBadWord } from "../moderation/filter.js";

/**
 * Stadt-Land-Fluss in a jam group: every member answers three categories with a random letter.
 * An own answer gives 2 points, an answer somebody else also gave 1 point. There is no dictionary:
 * the answers are shown to everybody at the end, the filter only stops insults.
 */
export const SLF_CATEGORIES = ["city", "country", "river"] as const;
export type SlfCategory = (typeof SLF_CATEGORIES)[number];
export type SlfAnswers = Record<SlfCategory, string | null>;

export const SLF_ROUND_SECONDS = 120;
const UNIQUE_POINTS = 2;
const SHARED_POINTS = 1;
const MIN_LENGTH = 2;
const MAX_LENGTH = 40;
/** Letters that work for all three categories. */
const LETTERS = "ABCDEFGHIKLMNOPRSTUVW";

export function pickSlfLetter(): string {
  return LETTERS[randomInt(LETTERS.length)]!;
}

function normalizeAnswer(input: unknown, letter: string): string | null {
  if (input === null || input === undefined) return null;
  if (typeof input !== "string") throw new InvalidWordError("An answer must be text");
  const answer = input.trim().replace(/\s+/g, " ").normalize("NFC");
  if (!answer) return null;
  const characters = [...answer];
  if (characters.length < MIN_LENGTH || characters.length > MAX_LENGTH) throw new InvalidWordError("Answer has the wrong length");
  if (!/^[\p{L}\p{M} '’.-]+$/u.test(answer)) throw new InvalidWordError("Answer may only contain letters");
  if (baseLetter(characters[0]!.toUpperCase()) !== letter) throw new InvalidWordError("Answer starts with the wrong letter");
  if (findBadWord(answer)) throw new InvalidWordError("Answer was stopped by the filter");
  return answer;
}

/** Empty answers stay allowed (they give no points), anything else wrong is an InvalidWordError. */
export function normalizeSlfAnswers(input: Record<string, unknown>, letter: string): SlfAnswers {
  return {
    city: normalizeAnswer(input.city, letter),
    country: normalizeAnswer(input.country, letter),
    river: normalizeAnswer(input.river, letter)
  };
}

function comparable(answer: string): string {
  return [...answer.toUpperCase()].map(baseLetter).join("").replace(/[^A-Z]/g, "");
}

/** Points per player, in the order of `players`. */
export function scoreSlf(players: readonly SlfAnswers[]): number[] {
  return players.map((player) =>
    SLF_CATEGORIES.reduce((points, category) => {
      const answer = player[category];
      if (!answer) return points;
      const same = players.filter((other) => {
        const otherAnswer = other[category];
        return otherAnswer !== null && comparable(otherAnswer) === comparable(answer);
      }).length;
      return points + (same > 1 ? SHARED_POINTS : UNIQUE_POINTS);
    }, 0)
  );
}
