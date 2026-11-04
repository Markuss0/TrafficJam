import assert from "node:assert/strict";
import { test } from "node:test";
import { isValidBet, type JamBet, resolveBets } from "./bets.js";

const start = new Date("2030-01-01T12:00:00Z");
const bet = (username: string, minutes: number, startedAfterMinutes = 0): JamBet => ({
  userId: username,
  username,
  minutes,
  createdAt: new Date(start.getTime() + startedAfterMinutes * 60_000)
});
const after = (minutes: number) => new Date(start.getTime() + minutes * 60_000);

test("only whole minutes from 1 to 600 are valid", () => {
  for (const minutes of [1, 30, 600]) assert.equal(isValidBet(minutes), true);
  for (const minutes of [0, -5, 601, 1.5, "10", null, undefined]) assert.equal(isValidBet(minutes), false);
});

test("the closest guess wins", () => {
  const result = resolveBets([bet("Anna", 10), bet("Ben", 28), bet("Cem", 60)], after(30));
  assert.equal(result?.winner.username, "Ben");
  assert.equal(result?.actualMinutes, 30);
});

test("a guess counts from the moment it was made", () => {
  const result = resolveBets([bet("Anna", 25), bet("Ben", 10, 20)], after(30));
  assert.equal(result?.winner.username, "Ben");
  assert.equal(result?.actualMinutes, 10);
});

test("on a tie the earlier guess wins", () => {
  const result = resolveBets([bet("Spaet", 10, 2), bet("Frueh", 12)], after(12));
  assert.equal(result?.winner.username, "Frueh");
});

test("no guesses, no winner", () => {
  assert.equal(resolveBets([], after(5)), null);
});
