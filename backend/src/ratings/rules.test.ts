import assert from "node:assert/strict";
import { test } from "node:test";
import { cleanComment, isPointlessComment, isRatingReason, positiveShare, ratingBadge, reviewFlags } from "./rules.js";

test("percent and badges only from ten ratings on", () => {
  assert.equal(positiveShare(9, 9), null);
  assert.equal(positiveShare(9, 10), 90);
  assert.equal(ratingBadge(9, 9, false), null);
  assert.equal(ratingBadge(9, 10, false), "trusted");
  assert.equal(ratingBadge(8, 10, false), null);
  assert.equal(ratingBadge(4, 10, false), "warning");
  assert.equal(ratingBadge(5, 10, false), null);
});

test("a banned driver loses the trusted badge", () => {
  assert.equal(ratingBadge(10, 10, true), null);
  assert.equal(ratingBadge(1, 10, true), "warning");
});

test("only known reasons", () => {
  assert.equal(isRatingReason("spam"), true);
  assert.equal(isRatingReason("rude"), false);
  assert.equal(isRatingReason(undefined), false);
});

const plain = { value: -1, comment: "War sehr unfreundlich im Chat", reportedRaterBefore: false, raterDownsLastWeek: 1, messages: 20, sharedGroups: 0, games: 0, newAccountDownsNearby: 0 };

test("warning signs for the admin", () => {
  assert.deepEqual(reviewFlags(plain), []);
  assert.deepEqual(reviewFlags({ ...plain, reportedRaterBefore: true }), ["revenge"]);
  assert.deepEqual(reviewFlags({ ...plain, raterDownsLastWeek: 5 }), ["serial"]);
  assert.deepEqual(reviewFlags({ ...plain, messages: 2 }), ["little_contact"]);
  assert.deepEqual(reviewFlags({ ...plain, messages: 0, sharedGroups: 1 }), []);
  assert.deepEqual(reviewFlags({ ...plain, newAccountDownsNearby: 2 }), ["new_accounts"]);
});

test("comment needs 10 to 200 characters", () => {
  assert.equal(cleanComment("zu kurz"), null);
  assert.equal(cleanComment("  Sehr   nett, danke!  "), "Sehr nett, danke!");
  assert.equal(cleanComment("x".repeat(201)), null);
  assert.equal(cleanComment(42), null);
});

test("pointless comments are a warning sign, also on a thumbs up", () => {
  assert.equal(isPointlessComment("aaaaaaaaaa"), true);
  assert.equal(isPointlessComment("asdfasdfasdf"), true);
  assert.equal(isPointlessComment("..........!!"), true);
  assert.equal(isPointlessComment("Hat mir die Rettungsgasse erklärt"), false);
  assert.equal(isPointlessComment("Очень вежливый водитель"), false);
  assert.deepEqual(reviewFlags({ ...plain, value: 1, comment: "aaaaaaaaaa", messages: 0 }), ["pointless_comment"]);
  assert.deepEqual(reviewFlags({ ...plain, value: 1, messages: 0 }), []);
});
