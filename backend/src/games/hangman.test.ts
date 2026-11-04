import assert from "node:assert/strict";
import { test } from "node:test";
import {
  applyGuess,
  createHangmanBoard,
  hangmanWrongGuesses,
  isHangmanSolved,
  maskHangmanWord,
  normalizeHangmanWord
} from "./hangman.js";
import { InvalidMoveError } from "./logic.js";
import { InvalidWordError } from "./words.js";

const guess = (board: string, word: string, letters: string) =>
  [...letters].reduce((current, letter) => applyGuess(current, { word }, letter.charCodeAt(0)), board);

test("words are trimmed and upper-cased, accents stay", () => {
  assert.equal(normalizeHangmanWord("  Stau "), "STAU");
  assert.equal(normalizeHangmanWord("müller"), "MÜLLER");
  assert.equal(normalizeHangmanWord("łódź"), "ŁÓDŹ");
});

test("unusable words are rejected", () => {
  for (const word of ["ab", "a".repeat(21), "zwei worte", "abc1", "", 42, undefined, "шоссе", "fuck", "Arschloch"]) {
    assert.throws(() => normalizeHangmanWord(word), InvalidWordError, String(word));
  }
});

test("a guess marks hit or miss and uncovers all matching letters", () => {
  const word = "ANNA";
  let board = guess(createHangmanBoard(), word, "N");
  assert.equal(board[13], "h");
  assert.equal(maskHangmanWord(board, { word }), "_NN_");
  board = guess(board, word, "X");
  assert.equal(board[23], "m");
  assert.equal(hangmanWrongGuesses(board), 1);
  assert.equal(isHangmanSolved(board, { word }), false);
  board = guess(board, word, "A");
  assert.equal(isHangmanSolved(board, { word }), true);
});

test("a base letter also finds accented and special letters", () => {
  const board = guess(createHangmanBoard(), "ŁÄNDER", "LA");
  assert.equal(maskHangmanWord(board, { word: "ŁÄNDER" }), "ŁÄ____");
});

test("invalid guesses are rejected", () => {
  const board = guess(createHangmanBoard(), "STAU", "S");
  assert.throws(() => applyGuess(board, { word: "STAU" }, 83), InvalidMoveError);
  assert.throws(() => applyGuess(board, { word: "STAU" }, 64), InvalidMoveError);
  assert.throws(() => applyGuess(board, { word: "STAU" }, 91), InvalidMoveError);
  assert.throws(() => applyGuess(board, { word: "STAU" }, 97), InvalidMoveError);
});
