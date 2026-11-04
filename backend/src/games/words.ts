import { findBadWord } from "../moderation/filter.js";

/** The word cannot be used: wrong length, not only letters, stopped by the filter or not allowed by the game. */
export class InvalidWordError extends Error {}

const SPECIAL_LETTERS: Record<string, string> = { "Ł": "L", "Đ": "D", "Ø": "O" };

/** A-Z form of an upper-case letter: Ä becomes A, so the same letter works in all languages. */
export function baseLetter(letter: string): string {
  const stripped = letter.normalize("NFD").replace(/\p{M}/gu, "");
  return SPECIAL_LETTERS[stripped] ?? stripped;
}

/** Trimmed, upper-case word ready to store, or InvalidWordError. */
export function normalizeGameWord(input: unknown, minLength: number, maxLength: number): string {
  if (typeof input !== "string") throw new InvalidWordError("A word is required");
  const word = input.trim().toUpperCase().normalize("NFC");
  const letters = [...word];
  if (letters.length < minLength || letters.length > maxLength) throw new InvalidWordError("Word has the wrong length");
  if (!letters.every((letter) => /^[A-Z]$/.test(baseLetter(letter)))) throw new InvalidWordError("Word may only contain letters");
  if (findBadWord(word)) throw new InvalidWordError("Word was stopped by the filter");
  return word;
}
