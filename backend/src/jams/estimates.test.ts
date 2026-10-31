import assert from "node:assert/strict";
import { test } from "node:test";
import { DEFAULT_LANES, estimateJam, jamTrend, MAX_MINUTES_TO_END } from "./estimates.js";

const base = { lengthMeters: 3000, averageSpeedKmh: 6, memberCount: 4, lanes: null, earlierLengthMeters: null };

test("cars come from length and lanes, at least the drivers we know", () => {
  assert.equal(estimateJam(base).lanes, DEFAULT_LANES);
  assert.equal(estimateJam(base).estimatedCars, 800);
  assert.equal(estimateJam({ ...base, lanes: 3 }).estimatedCars, 1200);
  assert.equal(estimateJam({ ...base, lengthMeters: 10, memberCount: 5 }).estimatedCars, 5);
});

test("time to the end is length divided by speed, with limits", () => {
  assert.equal(estimateJam(base).minutesToEnd, 30);
  // Standing still counts as crawling, so the time stays finite.
  assert.equal(estimateJam({ ...base, averageSpeedKmh: 0 }).minutesToEnd, 60);
  assert.equal(estimateJam({ ...base, lengthMeters: 20_000, averageSpeedKmh: 0 }).minutesToEnd, MAX_MINUTES_TO_END);
});

test("trend compares with the length some minutes ago", () => {
  assert.equal(jamTrend(3000, null), "steady");
  assert.equal(jamTrend(3000, 2700), "growing");
  assert.equal(jamTrend(2500, 2800), "shrinking");
  assert.equal(jamTrend(3000, 2900), "steady");
});
