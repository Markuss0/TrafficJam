import assert from "node:assert/strict";
import { test } from "node:test";
import { JamLanesService, lanesFromOverpass, overpassQuery } from "./lanes.js";

test("motorways count the lanes of one direction", () => {
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "motorway", lanes: "3", oneway: "yes" } }] }), 3);
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "motorway", lanes: "2" } }] }), 2);
});

test("two-way roads use the forward lanes or half of all lanes", () => {
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "primary", lanes: "4" } }] }), 2);
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "primary", lanes: "3", "lanes:forward": "2" } }] }), 2);
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "secondary", lanes: "1" } }] }), 1);
});

test("the biggest road wins, unknown or odd values give null", () => {
  assert.equal(lanesFromOverpass({
    elements: [{ tags: { highway: "tertiary", lanes: "2" } }, { tags: { highway: "motorway", lanes: "3" } }]
  }), 3);
  assert.equal(lanesFromOverpass({ elements: [] }), null);
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "motorway", lanes: "many" } }] }), null);
  assert.equal(lanesFromOverpass({ elements: [{ tags: { highway: "footway", lanes: "1" } }] }), null);
});

test("the query looks only near the jam", () => {
  assert.equal(overpassQuery(47.123456, 15.654321), "[out:json][timeout:10];way(around:60,47.12346,15.65432)[highway][lanes];out tags 10;");
});

function fakePool(group: { id: string; latitude: number; longitude: number } | null) {
  const updates: unknown[][] = [];
  return {
    updates,
    query: async (sql: string, values: unknown[] = []) => {
      if (sql.startsWith("UPDATE")) updates.push(values);
      return { rows: sql.trimStart().startsWith("SELECT") && group ? [group] : [] };
    }
  };
}

test("one group per run: stores the lanes, names the app, stores null on errors", async () => {
  const pool = fakePool({ id: "g1", latitude: 47, longitude: 15 });
  let headers: Record<string, string> = {};
  const service = new JamLanesService(pool as never, async (_url, init) => {
    headers = init.headers;
    return { ok: true, json: async () => ({ elements: [{ tags: { highway: "motorway", lanes: "3" } }] }) };
  });
  assert.equal(await service.fillNextGroup(), true);
  assert.deepEqual(pool.updates, [["g1", 3, null, null]]);
  assert.match(headers["User-Agent"]!, /TrafficJam/);

  const failing = new JamLanesService(pool as never, async () => { throw new Error("offline"); });
  await failing.fillNextGroup();
  assert.deepEqual(pool.updates[1], ["g1", null, null, null]);

  assert.equal(await new JamLanesService(fakePool(null) as never, async () => { throw new Error("unused"); }).fillNextGroup(), false);
});
