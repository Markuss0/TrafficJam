import assert from "node:assert/strict";
import test from "node:test";
import { AuthRateLimiter, MessagingRateLimiter, RateLimitExceededError } from "./rate-limit.js";

test("limits registration attempts per IP and resets after an hour", () => {
  let now = 1_000;
  const limiter = new AuthRateLimiter(() => now);
  for (let attempt = 0; attempt < 10; attempt++) limiter.checkRegistration("192.0.2.1");
  assert.throws(() => limiter.checkRegistration("192.0.2.1"), RateLimitExceededError);
  limiter.checkRegistration("192.0.2.2");
  now += 60 * 60_000;
  limiter.checkRegistration("192.0.2.1");
});

test("limits failed logins by normalized account and successful login resets them", () => {
  const limiter = new AuthRateLimiter(() => 1_000);
  for (let attempt = 0; attempt < 10; attempt++) {
    limiter.checkLogin(`192.0.2.${attempt}`, "Driver@Example.com");
    limiter.recordLoginFailure("driver@example.com");
  }
  assert.throws(
    () => limiter.checkLogin("198.51.100.1", " DRIVER@example.com "),
    RateLimitExceededError
  );
  limiter.resetLoginFailures("driver@example.com");
  limiter.checkLogin("198.51.100.1", "driver@example.com");
});

test("limits all login requests per IP", () => {
  const limiter = new AuthRateLimiter(() => 1_000);
  for (let attempt = 0; attempt < 30; attempt++) {
    limiter.checkLogin("192.0.2.1", `driver${attempt}@example.com`);
  }
  assert.throws(
    () => limiter.checkLogin("192.0.2.1", "another@example.com"),
    (error: unknown) => error instanceof RateLimitExceededError && error.retryAfterSeconds === 900
  );
});

test("limits chat requests and messages per session", () => {
  let now = 1_000;
  const limiter = new MessagingRateLimiter(() => now);
  for (let attempt = 0; attempt < 10; attempt++) limiter.checkMessageRequest("token-a");
  assert.throws(() => limiter.checkMessageRequest("token-a"), RateLimitExceededError);
  limiter.checkMessageRequest("token-b");

  for (let attempt = 0; attempt < 30; attempt++) limiter.checkMessage("token-a");
  assert.throws(() => limiter.checkMessage("token-a"), RateLimitExceededError);
  now += 60_000;
  limiter.checkMessage("token-a");
});
