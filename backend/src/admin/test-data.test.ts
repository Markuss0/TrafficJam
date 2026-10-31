import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser } from "../auth/types.js";
import { NotAdminError } from "../moderation/service.js";
import { isTestEmail, TEST_EMAIL_DOMAIN, TestDataService } from "./test-data.js";

// Admins may use a test address too; they are never deleted.
const admin = { id: "admin-id", email: "test-george@trafficjam.test" } as AuthenticatedUser;
const adminEmails = [admin.email, "other-admin@trafficjam.test"];
const tester = { id: "tester-id", email: "test-abc@trafficjam.test" } as AuthenticatedUser;

function auth(users: Record<string, AuthenticatedUser>) {
  return { getProfile: async (token: string) => users[token]! };
}

/** Fake database that records every query and answers the summary with fixed counts. */
function fakePool(accounts: number) {
  const queries: Array<{ sql: string; values: unknown[] }> = [];
  return {
    queries,
    query: async (sql: string, values: unknown[] = []) => {
      queries.push({ sql, values });
      if (sql.includes("AS accounts")) {
        return { rows: [{ accounts, usernames: ["Fahrer-1234", "Test-Stau 1"], reports: 3, chats: 2, group_messages: 5, groups: 1 }] };
      }
      if (sql.includes("AS voice")) return { rows: [{ voice: "v1.m4a", photo: null }, { voice: null, photo: "p1.jpg" }] };
      return { rows: [] };
    }
  } as never as { queries: Array<{ sql: string; values: unknown[] }>; query: (sql: string, values?: unknown[]) => Promise<{ rows: unknown[] }> };
}

function service(pool: ReturnType<typeof fakePool>, removed: string[] = []) {
  const store = { remove: async (file: string) => { removed.push(file); } };
  return new TestDataService(
    pool as never,
    auth({ admin, tester }),
    adminEmails,
    store,
    store
  );
}

test("only addresses of the test domain count as test accounts", () => {
  assert.equal(isTestEmail("test-1a2b3c@trafficjam.test"), true);
  assert.equal(isTestEmail("jam-seed-3@TrafficJam.Test"), true);
  assert.equal(isTestEmail("radio-test@trafficjam.test"), true);
  assert.equal(isTestEmail("george@example.com"), false);
  assert.equal(isTestEmail("trafficjam.test@gmail.com"), false);
});

test("the preview shows counts and deletes nothing", async () => {
  const pool = fakePool(4);
  const summary = await service(pool).preview("admin");
  assert.deepEqual(summary, {
    accounts: 4, usernames: ["Fahrer-1234", "Test-Stau 1"], reports: 3, chats: 2, groupMessages: 5, groups: 1
  });
  assert.equal(pool.queries.some((query) => /DELETE/.test(query.sql)), false);
});

test("only admins may look or delete", async () => {
  const pool = fakePool(4);
  await assert.rejects(service(pool).preview("tester"), NotAdminError);
  await assert.rejects(service(pool).remove("tester"), NotAdminError);
  assert.equal(pool.queries.length, 0);
});

test("removing deletes only test accounts, never an admin, and their files", async () => {
  const pool = fakePool(4);
  const removedFiles: string[] = [];
  const summary = await service(pool, removedFiles).remove("admin");
  assert.equal(summary.accounts, 4);
  const deletes = pool.queries.filter((query) => query.sql.includes("DELETE"));
  assert.equal(deletes.length, 2);
  for (const query of deletes) {
    assert.match(query.sql, /LIKE '%' \|\| \$1 AND u\.id <> \$2 AND NOT \(lower\(u\.email\) = ANY\(\$3::text\[\]\)\)/);
    assert.deepEqual(query.values, [TEST_EMAIL_DOMAIN, admin.id, adminEmails]);
  }
  assert.match(deletes[1]!.sql, /^DELETE FROM users WHERE id IN/);
  assert.deepEqual(removedFiles, ["v1.m4a", "p1.jpg"]);
});

test("with no test accounts nothing is deleted", async () => {
  const pool = fakePool(0);
  await service(pool).remove("admin");
  assert.equal(pool.queries.some((query) => query.sql.includes("DELETE")), false);
});
