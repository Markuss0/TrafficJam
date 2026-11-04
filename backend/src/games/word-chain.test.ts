import assert from "node:assert/strict";
import { test } from "node:test";
import { addChainWord, requiredLetter, secondsLeft, WORD_CHAIN_SECONDS } from "./word-chain.js";
import { InvalidWordError } from "./words.js";

test("the first word is free, later words start with the last letter", () => {
  let words = addChainWord([], "stau");
  assert.deepEqual(words, ["STAU"]);
  assert.equal(requiredLetter(words), "U");
  words = addChainWord(words, "Unfall");
  assert.equal(requiredLetter(words), "L");
  assert.throws(() => addChainWord(words, "Auto"), InvalidWordError);
});

test("accented letters count as their base letter", () => {
  assert.equal(requiredLetter(["KAFFÉ"]), "E");
  assert.deepEqual(addChainWord(["KAFFÉ"], "Ézsiás"), ["KAFFÉ", "ÉZSIÁS"]);
  assert.deepEqual(addChainWord(["BUS"], "šofér"), ["BUS", "ŠOFÉR"]);
});

test("repeated, invalid and insulting words are rejected", () => {
  assert.throws(() => addChainWord(["STAU", "UFER"], "stau"), InvalidWordError);
  for (const word of ["ab", "zwei worte", "a1b", "", 3, "Arschloch"]) {
    assert.throws(() => addChainWord([], word), InvalidWordError, String(word));
  }
});

test("seconds left count down to zero", () => {
  const start = new Date(1_000_000);
  assert.equal(secondsLeft(start, 1_000_000), WORD_CHAIN_SECONDS);
  assert.equal(secondsLeft(start, 1_000_000 + 10_500), WORD_CHAIN_SECONDS - 10);
  assert.equal(secondsLeft(start, 1_000_000 + WORD_CHAIN_SECONDS * 1000), 0);
  assert.equal(secondsLeft(start, 1_000_000 + 999_000), 0);
});
