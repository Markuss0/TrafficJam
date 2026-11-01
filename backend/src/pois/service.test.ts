import assert from "node:assert/strict";
import { test } from "node:test";
import { PoiService, poisFromOverpass, tileKey, tileQuery, tilesAround } from "./service.js";

test("tiles cover the radius around the driver", () => {
  assert.equal(tileKey(47.07, 15.44), "188:61");
  assert.deepEqual(tilesAround(47.07, 15.44, 1_000), ["188:61"]);
  // 13 km around Graz touches the neighbouring tiles.
  const tiles = tilesAround(47.07, 15.44, 13_000);
  assert.ok(tiles.includes("188:61") && tiles.length >= 4 && tiles.length <= 9);
});

test("the query asks only for the four kinds of places in the tile", () => {
  const query = tileQuery("188:61");
  assert.match(query, /\(47\.0000,15\.2500,47\.2500,15\.5000\)/);
  assert.match(query, /rest_area\|services/);
  assert.match(query, /"hgv"~"\^\(yes\|designated\)\$"/);
  assert.match(query, /"amenity"="fuel"/);
});

test("answers become places with kind, name and position", () => {
  const pois = poisFromOverpass({
    elements: [
      { type: "way", id: 1, center: { lat: 47.1, lon: 15.4 }, tags: { highway: "rest_area", name: "Rastplatz Kaiserwald" } },
      { type: "node", id: 2, lat: 47.2, lon: 15.3, tags: { amenity: "fuel", brand: "OMV" } },
      { type: "way", id: 3, center: { lat: 47.3, lon: 15.2 }, tags: { amenity: "parking", hgv: "designated" } },
      { type: "way", id: 4, center: { lat: 47.3, lon: 15.2 }, tags: { highway: "services", name: "Raststation Gleisdorf" } },
      { type: "node", id: 5, lat: 47.3, lon: 15.2, tags: { amenity: "parking", hgv: "no" } },
      { type: "node", id: 6, tags: { amenity: "fuel" } }
    ]
  });
  assert.deepEqual(pois, [
    { id: "way/1", kind: "rest_area", name: "Rastplatz Kaiserwald", latitude: 47.1, longitude: 15.4 },
    { id: "node/2", kind: "fuel", name: "OMV", latitude: 47.2, longitude: 15.3 },
    { id: "way/3", kind: "truck_parking", name: null, latitude: 47.3, longitude: 15.2 },
    { id: "way/4", kind: "services", name: "Raststation Gleisdorf", latitude: 47.3, longitude: 15.2 }
  ]);
});

function fakePool(nextTile: string | null) {
  const queries: Array<{ sql: string; values: unknown[] }> = [];
  return {
    queries,
    query: async (sql: string, values: unknown[] = []) => {
      queries.push({ sql, values });
      if (sql.includes("FROM poi_tiles") && sql.trimStart().startsWith("SELECT")) return { rows: nextTile ? [{ tile_key: nextTile }] : [] };
      if (sql.includes("FROM current_driver_locations")) return { rows: [{ latitude: 47.07, longitude: 15.44, radius: 1_000 }] };
      return { rows: [] };
    }
  };
}

const auth = { getProfile: async () => ({ id: "u1" }) } as never;

test("listing queues the tiles around the driver", async () => {
  const pool = fakePool(null);
  await new PoiService(pool as never, auth).listPois("token");
  const queued = pool.queries.find((query) => query.sql.startsWith("INSERT INTO poi_tiles"));
  assert.deepEqual(queued?.values, [["188:61"]]);
});

test("one tile per run: stores the places, names the app, retries later on errors", async () => {
  const pool = fakePool("188:61");
  let headers: Record<string, string> = {};
  const service = new PoiService(pool as never, auth, async (_url, init) => {
    headers = init.headers;
    return { ok: true, json: async () => ({ elements: [{ type: "node", id: 2, lat: 47.2, lon: 15.3, tags: { amenity: "fuel" } }] }) };
  });
  assert.equal(await service.fetchNextTile(), true);
  assert.match(headers["User-Agent"]!, /TrafficJam/);
  assert.ok(pool.queries.some((query) => query.sql.trimStart().startsWith("INSERT INTO pois")));
  assert.ok(pool.queries.some((query) => query.sql.startsWith("UPDATE poi_tiles SET fetched_at = now() WHERE")));

  const failing = fakePool("188:61");
  await new PoiService(failing as never, auth, async () => { throw new Error("busy"); }).fetchNextTile();
  assert.ok(failing.queries.some((query) => query.sql.includes("+ interval '1 hour'")));

  assert.equal(await new PoiService(fakePool(null) as never, auth).fetchNextTile(), false);
});
