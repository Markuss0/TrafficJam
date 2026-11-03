import assert from "node:assert/strict";
import { test } from "node:test";
import { namesFromOverpass, namesQuery, RoadNameService } from "./names.js";

test("the road number wins over the name, bigger roads first", () => {
  const names = namesFromOverpass({
    elements: [
      { type: "way", tags: { highway: "residential", name: "Bahnhofstraße" } },
      { type: "way", tags: { highway: "motorway", ref: "A2;E66", name: "Süd Autobahn" } },
      { type: "way", tags: { highway: "primary", name: "Grazer Straße" } }
    ]
  }, 47.1, 15.7);
  assert.equal(names.road, "A2");
});

test("a road without number keeps its name; no road gives null", () => {
  assert.equal(namesFromOverpass({ elements: [{ type: "way", tags: { highway: "primary", name: "Grazer Straße" } }] }, 0, 0).road, "Grazer Straße");
  assert.equal(namesFromOverpass({ elements: [{ type: "way", tags: { highway: "footway", name: "Weg" } }] }, 0, 0).road, null);
});

test("the nearest town is the place, villages count as a bit further away", () => {
  const names = namesFromOverpass({
    elements: [
      { type: "node", lat: 47.106, lon: 15.706, tags: { place: "village", name: "Kleindorf" } },
      { type: "node", lat: 47.11, lon: 15.71, tags: { place: "town", name: "Gleisdorf" } },
      { type: "node", lat: 47.3, lon: 15.9, tags: { place: "city", name: "Weit weg" } }
    ]
  }, 47.1, 15.7);
  assert.equal(names.place, "Gleisdorf");
  assert.equal(namesFromOverpass({ elements: [] }, 0, 0).place, null);
});

test("one query asks for nearby roads and towns", () => {
  const query = namesQuery(47.123456, 15.654321, 60);
  assert.match(query, /way\(around:60,47\.12346,15\.65432\)\[highway\]/);
  assert.match(query, /node\(around:12000,47\.12346,15\.65432\)\[place~"\^\(city\|town\|village\)\$"\]\[name\]/);
});

function fakePool(cachedRoad: string | null | undefined) {
  const queries: string[] = [];
  return {
    queries,
    query: async (sql: string) => {
      queries.push(sql);
      if (sql.includes("FROM current_driver_locations")) return { rows: [{ latitude: 47.1, longitude: 15.7 }] };
      if (sql.includes("FROM road_names")) return { rows: cachedRoad === undefined ? [] : [{ road: cachedRoad }] };
      return { rows: [] };
    }
  };
}

const auth = { getProfile: async () => ({ id: "u1" }) } as never;

test("the own road comes from the cache, else from one throttled lookup", async () => {
  let requests = 0;
  const fetchFn = async () => {
    requests++;
    return { ok: true, json: async () => ({ elements: [{ type: "way", tags: { highway: "motorway", ref: "A2" } }] }) };
  };
  assert.equal(await new RoadNameService(fakePool("S6") as never, auth, fetchFn).ownRoad("t"), "S6");
  assert.equal(requests, 0);

  let clock = 100_000;
  const pool = fakePool(undefined);
  const service = new RoadNameService(pool as never, auth, fetchFn, "url", () => clock);
  assert.equal(await service.ownRoad("t"), "A2");
  assert.ok(pool.queries.some((sql) => sql.includes("INSERT INTO road_names")));
  // A second lookup right away is skipped (neutral name in the app).
  assert.equal(await service.ownRoad("t"), null);
  clock += 6_000;
  assert.equal(await service.ownRoad("t"), "A2");
  assert.equal(requests, 2);
});
