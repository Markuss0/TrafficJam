import { baseLetter, InvalidWordError, normalizeGameWord } from "./words.js";

/**
 * Wörter-Kette: players take turns, each word starts with the last letter of the previous one.
 * Whoever runs out of time loses. There is no dictionary: the filter only stops insults.
 */
export interface WordChainSecret {
  words: string[];
}

export const WORD_CHAIN_SECONDS = 60;
/** A very long game ends as a draw. */
export const WORD_CHAIN_MAX_WORDS = 40;
const MIN_LENGTH = 3;
const MAX_LENGTH = 24;

/** The letter the next word has to start with, null for the first word. */
export function requiredLetter(words: readonly string[]): string | null {
  const last = words.at(-1);
  return last ? baseLetter([...last].at(-1)!) : null;
}

/** The chain with the new word, or InvalidWordError. */
export function addChainWord(words: readonly string[], input: unknown): string[] {
  const word = normalizeGameWord(input, MIN_LENGTH, MAX_LENGTH);
  const required = requiredLetter(words);
  if (required && baseLetter([...word][0]!) !== required) throw new InvalidWordError("Word starts with the wrong letter");
  if (words.includes(word)) throw new InvalidWordError("Word was already played");
  return [...words, word];
}

export function secondsLeft(lastChange: Date, now: number = Date.now()): number {
  return Math.max(0, Math.ceil(WORD_CHAIN_SECONDS - (now - lastChange.getTime()) / 1000));
}
