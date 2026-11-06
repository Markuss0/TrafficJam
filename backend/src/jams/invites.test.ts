import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { RealtimeEventBus, type JamInvitedEvent } from "../realtime/events.js";
import { JamService } from "./service.js";

const auth = {
  getProfile: async () => ({ id: "u1", displayName: "Lena" }) as AuthenticatedUser
} as unknown as AuthOperations;

const slowDriver = (id: string, offset: number) => ({
  user_id: id, latitude: 47 + offset, longitude: 16, bearing_degrees: 90, speed_kmh: 5
});

test("drivers found in a jam are invited, not added as members", async () => {
  const statements: string[] = [];
  const query = async (sql: string) => {
    statements.push(sql);
    if (sql.includes("FROM current_driver_locations")) {
      return { rows: [slowDriver("a", 0), slowDriver("b", 0.0005), slowDriver("c", 0.001)] };
    }
    if (sql.includes("INSERT INTO jam_groups")) return { rows: [{ id: "g1", name: "Stau", road: null, place_name: null }] };
    if (sql.includes("INSERT INTO jam_group_invites")) {
      return { rows: [{ user_id: "a", created: true }, { user_id: "b", created: true }, { user_id: "c", created: false }] };
    }
    return { rows: [] };
  };
  const pool = { query, connect: async () => ({ query, release() {} }) };
  const events = new RealtimeEventBus();
  const invited: JamInvitedEvent[] = [];
  events.onJamInvited((event) => invited.push(event));

  await new JamService(pool as never, auth, events, undefined, 10).runDetection();

  assert.ok(!statements.some((sql) => sql.includes("INSERT INTO jam_group_members")));
  assert.ok(!statements.some((sql) => sql.includes("INSERT INTO jam_group_messages")));
  // Only a new invitation notifies, a driver who is still in the jam is not asked again.
  assert.deepEqual(invited.map((event) => event.userId), ["a", "b"]);
  assert.equal(invited[0]!.groupId, "g1");
});

test("a declined invitation is remembered for this jam", async () => {
  const calls: Array<{ sql: string; values: unknown[] }> = [];
  const pool = {
    query: async (sql: string, values: unknown[]) => {
      calls.push({ sql, values });
      return { rows: [] };
    }
  };
  await new JamService(pool as never, auth, undefined, undefined, 10).declineJamInvite("token", "g1");
  assert.equal(calls.length, 1);
  assert.match(calls[0]!.sql, /declined_at/);
  assert.deepEqual(calls[0]!.values, ["g1", "u1"]);
});
