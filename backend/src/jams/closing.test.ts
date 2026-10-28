import assert from "node:assert/strict";
import { test } from "node:test";
import type { Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import type { VoiceStore } from "../voice/store.js";
import { DEFAULT_CLOSE_AFTER_HOURS, jamGroupClosesAt, loadJamGroupCloseHours } from "./closing.js";
import { JamService } from "./service.js";

test("closing time defaults to 10 hours and can be set by JAM_GROUP_CLOSE_HOURS", () => {
  assert.equal(loadJamGroupCloseHours({}), DEFAULT_CLOSE_AFTER_HOURS);
  assert.equal(DEFAULT_CLOSE_AFTER_HOURS, 10);
  assert.equal(loadJamGroupCloseHours({ JAM_GROUP_CLOSE_HOURS: "0.5" }), 0.5);
  assert.throws(() => loadJamGroupCloseHours({ JAM_GROUP_CLOSE_HOURS: "0" }));
  assert.throws(() => loadJamGroupCloseHours({ JAM_GROUP_CLOSE_HOURS: "zehn" }));
});

test("a running jam has no closing time", () => {
  assert.equal(jamGroupClosesAt(null, 10), null);
});

test("a jam missed only briefly does not count as over yet", () => {
  const now = new Date("2030-01-01T12:00:00Z");
  assert.equal(jamGroupClosesAt(new Date("2030-01-01T11:58:00Z"), 10, now), null);
});

test("an ended jam closes its group 10 hours after the jam was over", () => {
  const now = new Date("2030-01-01T12:00:00Z");
  const closesAt = jamGroupClosesAt(new Date("2030-01-01T11:50:00Z"), 10, now);
  assert.equal(closesAt?.toISOString(), "2030-01-01T21:50:00.000Z");
});

test("closing ended groups deletes them and their voice files", async () => {
  const queries: Array<{ sql: string; values: unknown[] }> = [];
  const pool = {
    query: async (sql: string, values: unknown[]) => {
      queries.push({ sql, values });
      return {
        rows: [
          { group_id: "g1", voice_file: "a.m4a" },
          { group_id: "g1", voice_file: "b.m4a" },
          { group_id: "g2", voice_file: null }
        ]
      };
    }
  } as unknown as Pool;
  const removed: string[] = [];
  const voiceStore = { remove: async (file: string) => void removed.push(file) } as unknown as VoiceStore;
  const service = new JamService(pool, {} as AuthOperations, undefined, voiceStore, 10);

  assert.equal(await service.closeEndedGroups(), 2);
  assert.match(queries[0]!.sql, /DELETE FROM jam_groups/);
  assert.deepEqual(queries[0]!.values, [10]);
  assert.deepEqual(removed, ["a.m4a", "b.m4a"]);
});
