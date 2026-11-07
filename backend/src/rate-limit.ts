import { createHash } from "node:crypto";

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;

interface Entry {
  count: number;
  resetAt: number;
}

class FixedWindowLimiter {
  private readonly entries = new Map<string, Entry>();

  constructor(
    private readonly limit: number,
    private readonly windowMs: number,
    private readonly maxEntries = 10_000,
    private readonly now: () => number = Date.now
  ) {}

  consume(key: string): number | null {
    this.prune();
    const now = this.now();
    const current = this.entries.get(key);
    if (!current || current.resetAt <= now) {
      this.ensureCapacity();
      this.entries.set(key, { count: 1, resetAt: now + this.windowMs });
      return null;
    }
    if (current.count >= this.limit) return secondsUntil(current.resetAt, now);
    current.count += 1;
    return null;
  }

  retryAfter(key: string): number | null {
    const now = this.now();
    const current = this.entries.get(key);
    if (!current || current.resetAt <= now || current.count < this.limit) return null;
    return secondsUntil(current.resetAt, now);
  }

  reset(key: string): void {
    this.entries.delete(key);
  }

  private prune(): void {
    const now = this.now();
    for (const [key, entry] of this.entries) {
      if (entry.resetAt <= now) this.entries.delete(key);
    }
  }

  private ensureCapacity(): void {
    if (this.entries.size < this.maxEntries) return;
    const oldestKey = this.entries.keys().next().value as string | undefined;
    if (oldestKey) this.entries.delete(oldestKey);
  }
}

export class RateLimitExceededError extends Error {
  constructor(readonly retryAfterSeconds: number) {
    super("Too many requests");
  }
}

export class AuthRateLimiter {
  private readonly registrations: FixedWindowLimiter;
  private readonly loginRequests: FixedWindowLimiter;
  private readonly loginFailures: FixedWindowLimiter;
  private readonly passwordResets: FixedWindowLimiter;

  constructor(now: () => number = Date.now) {
    this.passwordResets = new FixedWindowLimiter(5, HOUR, 10_000, now);
    this.registrations = new FixedWindowLimiter(10, HOUR, 10_000, now);
    this.loginRequests = new FixedWindowLimiter(30, 15 * MINUTE, 10_000, now);
    this.loginFailures = new FixedWindowLimiter(10, 15 * MINUTE, 10_000, now);
  }

  checkRegistration(ip: string): void {
    throwIfLimited(this.registrations.consume(ip));
  }

  checkLogin(ip: string, email: string): void {
    throwIfLimited(this.loginRequests.consume(ip));
    throwIfLimited(this.loginFailures.retryAfter(emailKey(email)));
  }

  /** Limits per sender and per address, so nobody can flood an inbox or guess codes. */
  checkPasswordReset(ip: string, email: string): void {
    throwIfLimited(this.passwordResets.consume(ip));
    throwIfLimited(this.passwordResets.consume(emailKey(email)));
  }

  recordLoginFailure(email: string): void {
    this.loginFailures.consume(emailKey(email));
  }

  resetLoginFailures(email: string): void {
    this.loginFailures.reset(emailKey(email));
  }
}

/** At most 5 traffic reports per user in 10 minutes. */
export class TrafficReportRateLimiter {
  private readonly reports: FixedWindowLimiter;

  constructor(now: () => number = Date.now) {
    this.reports = new FixedWindowLimiter(5, 10 * MINUTE, 10_000, now);
  }

  checkReport(userId: string): void {
    throwIfLimited(this.reports.consume(userId));
  }
}

/**
 * Against spam: per session at most 10 chat requests in 10 minutes and 30 messages
 * (text or voice, private or group) per minute.
 */
export class MessagingRateLimiter {
  private readonly requests: FixedWindowLimiter;
  private readonly messages: FixedWindowLimiter;

  constructor(now: () => number = Date.now) {
    this.requests = new FixedWindowLimiter(10, 10 * MINUTE, 10_000, now);
    this.messages = new FixedWindowLimiter(30, MINUTE, 10_000, now);
  }

  checkMessageRequest(accessToken: string): void {
    throwIfLimited(this.requests.consume(sessionKey(accessToken)));
  }

  checkMessage(accessToken: string): void {
    throwIfLimited(this.messages.consume(sessionKey(accessToken)));
  }
}

function sessionKey(accessToken: string): string {
  return createHash("sha256").update(accessToken).digest("hex");
}

function emailKey(email: string): string {
  return createHash("sha256").update(email.trim().toLowerCase()).digest("hex");
}

function throwIfLimited(retryAfter: number | null): void {
  if (retryAfter !== null) throw new RateLimitExceededError(retryAfter);
}

function secondsUntil(resetAt: number, now: number): number {
  return Math.max(1, Math.ceil((resetAt - now) / 1_000));
}
