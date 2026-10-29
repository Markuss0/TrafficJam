import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { RealtimeEventBus, type ModerationNoticeEvent } from "../realtime/events.js";
import { assertNotMuted, ModerationService, MutedError, muteDurationForStrikes, NotAdminError } from "./service.js";

function authFor(users: Record<string, Partial<AuthenticatedUser>>): AuthOperations {
  return { getProfile: async (token: string) => users[token] as AuthenticatedUser } as unknown as AuthOperations;
}

/** Fake database that counts strikes per user and records every query. */
function fakePool() {
  const strikes = new Map<string, number>();
  const queries: Array<{ sql: string; values: unknown[] }> = [];
  return {
    queries,
    query: async (sql: string, values: unknown[] = []) => {
      queries.push({ sql, values });
      const userId = values[0] as string;
      if (sql.startsWith("INSERT INTO user_strikes")) strikes.set(userId, (strikes.get(userId) ?? 0) + 1);
      if (sql.includes("count(*)::int AS count")) return { rows: [{ count: strikes.get(userId) ?? 0 }] };
      if (sql.startsWith("UPDATE users SET muted_until")) {
        return { rows: [{ muted_until: new Date(Date.now() + (values[1] as number) * 60_000) }] };
      }
      return { rows: [] };
    }
  };
}

test("strike steps: warning, 1 h, 24 h, then review by the admin", () => {
  assert.deepEqual([1, 2, 3, 4, 7].map(muteDurationForStrikes), [0, 60, 1_440, 1_440, 1_440]);
});

test("muted users cannot send until the mute ends", () => {
  const now = new Date("2030-01-01T12:00:00Z");
  assert.throws(() => assertNotMuted({ mutedUntil: "2030-01-01T13:00:00Z" }, now), MutedError);
  assert.doesNotThrow(() => assertNotMuted({ mutedUntil: "2030-01-01T11:00:00Z" }, now));
  assert.doesNotThrow(() => assertNotMuted({ mutedUntil: null }, now));
});

test("each strike moves one step further and tells the user live", async () => {
  const events = new RealtimeEventBus();
  const notices: ModerationNoticeEvent[] = [];
  events.onModerationNotice((notice) => notices.push(notice));
  const pool = fakePool();
  const moderation = new ModerationService(pool as never, authFor({}), events, "");

  const steps = [];
  for (let index = 0; index < 4; index++) steps.push(await moderation.addStrike("u1", "filter", "Schimpfwort"));
  assert.deepEqual(steps.map((step) => step.step), ["warning", "mute_1h", "mute_24h", "review"]);
  assert.equal(steps[0]!.mutedUntil, null);
  assert.ok(steps[1]!.mutedUntil);
  assert.equal(notices.length, 4);
  assert.equal(notices[0]!.userId, "u1");
});

test("only admins (ADMIN_EMAILS) see and decide reported cases", async () => {
  const pool = fakePool();
  const moderation = new ModerationService(
    pool as never,
    authFor({ admin: { id: "a", email: "George@Example.com", username: "George" }, other: { id: "o", email: "x@example.com" } }),
    undefined,
    "george@example.com, second@example.com"
  );
  assert.equal(moderation.isAdmin({ email: "GEORGE@example.com" }), true);
  await assert.rejects(moderation.listOpenCases("other"), NotAdminError);
  await assert.rejects(moderation.resolveCase("other", "u2", "ban"), NotAdminError);

  await moderation.resolveCase("admin", "u2", "ban");
  assert.ok(pool.queries.some((query) => query.sql.includes("SET banned_at = now()")));
  assert.ok(pool.queries.some((query) => query.sql.includes("UPDATE auth_sessions SET revoked_at")));
  const strike = await moderation.resolveCase("admin", "u3", "strike");
  assert.equal(strike?.step, "warning");
});
