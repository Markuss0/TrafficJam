import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { isJamClearing } from "./clearing.js";
import { JamService } from "./service.js";

test("a jam clears when at least half of its drivers are fast again", () => {
  assert.equal(isJamClearing([40, 50, 5]), true);
  assert.equal(isJamClearing([40, 5]), true);
  assert.equal(isJamClearing([40, 5, 5]), false);
  assert.equal(isJamClearing([30, 30]), false);
  assert.equal(isJamClearing([]), false);
});

const auth = { getProfile: async () => ({ id: "u1", displayName: "Lena" }) as AuthenticatedUser } as unknown as AuthOperations;

function poolWith(newReport: boolean) {
  const statements: string[] = [];
  const messages: unknown[][] = [];
  const pool = {
    query: async (sql: string, values: unknown[]) => {
      statements.push(sql);
      if (sql.includes("FROM jam_group_members WHERE group_id")) return { rowCount: 1, rows: [{}] };
      if (sql.includes("INSERT INTO jam_clearing_reports")) return { rowCount: newReport ? 1 : 0, rows: [] };
      if (sql.includes("INSERT INTO jam_group_messages")) {
        messages.push(values);
        return { rows: [{ id: "m1", created_at: new Date() }] };
      }
      if (sql.includes("WHERE g.id = $2")) {
        return { rows: [{ id: "g1", path: [], started_at: new Date(), length_meters: 0, average_speed_kmh: 0, member_count: 1, active_members: 1 }] };
      }
      return { rows: [] };
    }
  };
  return { service: new JamService(pool as never, auth, undefined, undefined, 10), statements, messages };
}

test("'Es geht wieder' marks the jam and is announced once per driver", async () => {
  const first = poolWith(true);
  await first.service.reportClearing("token", "g1");
  assert.ok(first.statements.some((sql) => sql.includes("SET clearing_since")));
  assert.equal(first.messages[0]![6], "jam_clearing_report");

  const again = poolWith(false);
  await again.service.reportClearing("token", "g1");
  assert.equal(again.messages.length, 0);
});
