import assert from "node:assert/strict";
import { test } from "node:test";
import { badgesFor } from "./points.js";

test("badges follow the confirmed reports", () => {
  assert.deepEqual(badgesFor(0, 0), []);
  assert.deepEqual(badgesFor(1, 0), ["first_report"]);
  assert.deepEqual(badgesFor(9, 9), ["first_report"]);
  assert.deepEqual(badgesFor(10, 0), ["first_report", "ten_reports"]);
  assert.deepEqual(badgesFor(30, 24), ["first_report", "ten_reports"]);
  assert.deepEqual(badgesFor(30, 25), ["first_report", "ten_reports", "jam_pro"]);
});
