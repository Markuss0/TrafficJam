import { findBadWord } from "../moderation/filter.js";
import { InvalidMoveError } from "./logic.js";

/**
 * Galgenmännchen: the inviter chooses a word, the invitee guesses letters. The board has one cell
 * per letter A-Z: "." open, "h" in the word, "m" not in the word. The word stays in `secret`.
 * Guessing uses A-Z only, a guessed letter also uncovers its accented forms (A finds Ä).
 */
export interface HangmanSecret {
  word: string;
}

export const HANGMAN_MAX_WRONG = 8;
const MIN_LENGTH = 3;
const MAX_LENGTH = 20;
const ALPHABET_SIZE = 26;
const LETTER_A = 65;
const SPECIAL_LETTERS: Record<string, string> = { "Ł": "L", "Đ": "D", "Ø": "O" };

/** The word cannot be used: wrong length, not only letters, or stopped by the filter. */
export class InvalidWordError extends Error {}

function baseLetter(letter: string): string {
  const stripped = letter.normalize("NFD").replace(/\p{M}/gu, "");
  return SPECIAL_LETTERS[stripped] ?? stripped;
}

/** Trimmed, upper-case word ready to store, or InvalidWordError. */
export function normalizeHangmanWord(input: unknown): string {
  if (typeof input !== "string") throw new InvalidWordError("A word is required");
  const word = input.trim().toUpperCase().normalize("NFC");
  const letters = [...word];
  if (letters.length < MIN_LENGTH || letters.length > MAX_LENGTH) throw new InvalidWordError("Word has the wrong length");
  if (!letters.every((letter) => /^[A-Z]$/.test(baseLetter(letter)))) throw new InvalidWordError("Word may only contain letters");
  if (findBadWord(word)) throw new InvalidWordError("Word was stopped by the filter");
  return word;
}

export function createHangmanBoard(): string {
  return ".".repeat(ALPHABET_SIZE);
}

/** `letter` is the code point of an upper-case letter A-Z. */
export function applyGuess(board: string, secret: HangmanSecret, letter: number): string {
  const index = letter - LETTER_A;
  if (!Number.isInteger(index) || index < 0 || index >= ALPHABET_SIZE) throw new InvalidMoveError("Not a letter");
  if (board[index] !== ".") throw new InvalidMoveError("Letter was already guessed");
  const found = [...secret.word].some((character) => baseLetter(character).charCodeAt(0) === letter);
  return board.slice(0, index) + (found ? "h" : "m") + board.slice(index + 1);
}

export function hangmanWrongGuesses(board: string): number {
  return [...board].filter((cell) => cell === "m").length;
}

/** The word with "_" for every letter not uncovered yet. */
export function maskHangmanWord(board: string, secret: HangmanSecret): string {
  return [...secret.word]
    .map((character) => (board[baseLetter(character).charCodeAt(0) - LETTER_A] === "h" ? character : "_"))
    .join("");
}

export function isHangmanSolved(board: string, secret: HangmanSecret): boolean {
  return !maskHangmanWord(board, secret).includes("_");
}
