import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { RealtimeEventBus, type JamMessageCreatedEvent } from "../realtime/events.js";
import { JamService } from "./service.js";

test("jam system messages carry a code and the name so each app can translate them", async () => {
  const inserts: unknown[][] = [];
  const pool = {
    query: async (sql: string, values: unknown[]) => {
      if (sql.startsWith("UPDATE jam_group_members")) return { rowCount: 1, rows: [] };
      if (sql.includes("SELECT COALESCE(nickname, username)")) return { rows: [{ username: "Lena" }] };
      if (sql.includes("INSERT INTO jam_group_messages")) {
        inserts.push(values);
        return { rows: [{ id: "m1", created_at: new Date("2030-01-01T00:00:00Z") }] };
      }
      return { rows: [] };
    }
  };
  const auth = {
    getProfile: async () => ({ id: "u1", displayName: "Lena" }) as AuthenticatedUser
  } as unknown as AuthOperations;
  const events = new RealtimeEventBus();
  const published: JamMessageCreatedEvent[] = [];
  events.onJamMessageCreated((event) => published.push(event));

  await new JamService(pool as never, auth, events, undefined, 10).leaveJamGroup("token", "g1");

  const values = inserts[0]!;
  assert.equal(values[2], "Lena hat die Gruppe verlassen.");
  assert.equal(values[6], "jam_left");
  assert.deepEqual(JSON.parse(values[7] as string), { name: "Lena" });
  assert.equal(published[0]!.message.systemCode, "jam_left");
  assert.deepEqual(published[0]!.message.systemArgs, { name: "Lena" });
});
