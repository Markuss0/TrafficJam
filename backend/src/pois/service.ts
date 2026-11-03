import type { Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import { OVERPASS_URL } from "../places/overpass.js";

/**
 * Rest areas, service areas, truck parking and fuel stations from OpenStreetMap (Overpass API,
 * no key). Loaded per tile of 0.25° x 0.25° only where drivers look, at most one request every
 * 30 seconds, and kept for 7 days. Data © OpenStreetMap contributors (ODbL); the app names the source.
 */
export type PoiKind = "rest_area" | "services" | "truck_parking" | "fuel";

export interface Poi {
  id: string;
  kind: PoiKind;
  name: string | null;
  latitude: number;
  longitude: number;
}

export const TILE_DEGREES = 0.25;
const KEEP_DAYS = 7;
const MAX_POIS = 400;
const USER_AGENT = "TrafficJam-Backend/1.0 (rest areas and truck parking, one request per 30 s at most)";

export function tileKey(latitude: number, longitude: number): string {
  return `${Math.floor(latitude / TILE_DEGREES)}:${Math.floor(longitude / TILE_DEGREES)}`;
}

/** Tiles that cover a circle (bounding box), e.g. the driver's radius. */
export function tilesAround(latitude: number, longitude: number, radiusMeters: number): string[] {
  const latDelta = radiusMeters / 111_320;
  const lonDelta = radiusMeters / (111_320 * Math.max(Math.cos((latitude * Math.PI) / 180), 0.1));
  const keys: string[] = [];
  for (let row = Math.floor((latitude - latDelta) / TILE_DEGREES); row <= Math.floor((latitude + latDelta) / TILE_DEGREES); row++) {
    for (let column = Math.floor((longitude - lonDelta) / TILE_DEGREES); column <= Math.floor((longitude + lonDelta) / TILE_DEGREES); column++) {
      keys.push(`${row}:${column}`);
    }
  }
  return keys;
}

export function tileQuery(key: string): string {
  const [row, column] = key.split(":").map(Number) as [number, number];
  const bbox = [row * TILE_DEGREES, column * TILE_DEGREES, (row + 1) * TILE_DEGREES, (column + 1) * TILE_DEGREES]
    .map((value) => value.toFixed(4))
    .join(",");
  return `[out:json][timeout:25];(` +
    `nwr["highway"~"^(rest_area|services)$"](${bbox});` +
    `nwr["amenity"="parking"]["hgv"~"^(yes|designated)$"](${bbox});` +
    `nwr["amenity"="fuel"](${bbox});` +
    `);out center tags;`;
}

interface OverpassElement {
  type: string;
  id: number;
  lat?: number;
  lon?: number;
  center?: { lat: number; lon: number };
  tags?: Record<string, string>;
}

/** Only the kinds we show; a truck stop that is also a fuel station counts as fuel. */
export function poisFromOverpass(answer: { elements?: OverpassElement[] }): Poi[] {
  const pois: Poi[] = [];
  for (const element of answer.elements ?? []) {
    const tags = element.tags ?? {};
    const latitude = element.lat ?? element.center?.lat;
    const longitude = element.lon ?? element.center?.lon;
    if (latitude === undefined || longitude === undefined) continue;
    const kind: PoiKind | null =
      tags.highway === "services" ? "services"
        : tags.highway === "rest_area" ? "rest_area"
          : tags.amenity === "fuel" ? "fuel"
            : tags.amenity === "parking" && (tags.hgv === "yes" || tags.hgv === "designated") ? "truck_parking"
              : null;
    if (!kind) continue;
    const name = (tags.name ?? tags.brand ?? tags.operator ?? "").trim().slice(0, 120) || null;
    pois.push({ id: `${element.type}/${element.id}`, kind, name, latitude, longitude });
  }
  return pois;
}

type Fetch = (url: string, init: { method: string; headers: Record<string, string>; body: string; signal: AbortSignal }) =>
  Promise<{ ok: boolean; json(): Promise<unknown> }>;

export class PoiService {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: Pick<AuthOperations, "getProfile">,
    private readonly fetchFn: Fetch = fetch as unknown as Fetch,
    private readonly url = OVERPASS_URL
  ) {}

  /** Places within the driver's radius; tiles not loaded yet are queued for the background job. */
  async listPois(accessToken: string): Promise<Poi[]> {
    const user = await this.auth.getProfile(accessToken);
    const own = await this.pool.query<{ latitude: number; longitude: number; radius: number }>(
      `SELECT ST_Y(l.position::geometry)::float8 AS latitude, ST_X(l.position::geometry)::float8 AS longitude,
              p.nearby_radius_meters AS radius
       FROM current_driver_locations l JOIN profiles p ON p.user_id = l.user_id
       WHERE l.user_id = $1`,
      [user.id]
    );
    const position = own.rows[0];
    if (!position) return [];
    const tiles = tilesAround(position.latitude, position.longitude, position.radius);
    await this.pool.query(
      `INSERT INTO poi_tiles (tile_key) SELECT unnest($1::text[])
       ON CONFLICT (tile_key) DO UPDATE SET requested_at = now()`,
      [tiles]
    );
    const rows = await this.pool.query<Poi>(
      `SELECT id, kind, name, ST_Y(position::geometry)::float8 AS latitude, ST_X(position::geometry)::float8 AS longitude
       FROM pois
       WHERE ST_DWithin(position, ST_SetSRID(ST_MakePoint($2, $1), 4326)::geography, $3)
       ORDER BY position <-> ST_SetSRID(ST_MakePoint($2, $1), 4326)::geography
       LIMIT $4`,
      [position.latitude, position.longitude, position.radius, MAX_POIS]
    );
    return rows.rows;
  }

  /** Loads the next requested tile that is missing or older than 7 days; false when there is none. */
  async fetchNextTile(): Promise<boolean> {
    const next = await this.pool.query<{ tile_key: string }>(
      `SELECT tile_key FROM poi_tiles
       WHERE requested_at >= now() - interval '1 day'
         AND (fetched_at IS NULL OR fetched_at <= now() - $1 * interval '1 day')
       ORDER BY fetched_at NULLS FIRST, requested_at DESC
       LIMIT 1`,
      [KEEP_DAYS]
    );
    const key = next.rows[0]?.tile_key;
    if (!key) return false;
    try {
      const response = await this.fetchFn(this.url, {
        method: "POST",
        headers: { "User-Agent": USER_AGENT, "Content-Type": "application/x-www-form-urlencoded" },
        body: `data=${encodeURIComponent(tileQuery(key))}`,
        signal: AbortSignal.timeout(60_000)
      });
      if (!response.ok) throw new Error("Overpass answered with an error");
      const pois = poisFromOverpass((await response.json()) as { elements?: OverpassElement[] });
      await this.pool.query("DELETE FROM pois WHERE tile_key = $1", [key]);
      if (pois.length > 0) {
        await this.pool.query(
          `INSERT INTO pois (id, tile_key, kind, name, position)
           SELECT p.id, $1, p.kind, p.name, ST_SetSRID(ST_MakePoint(p.longitude, p.latitude), 4326)::geography
           FROM jsonb_to_recordset($2::jsonb) AS p(id text, kind text, name text, latitude float8, longitude float8)
           ON CONFLICT (id) DO UPDATE SET tile_key = EXCLUDED.tile_key, kind = EXCLUDED.kind,
             name = EXCLUDED.name, position = EXCLUDED.position`,
          [key, JSON.stringify(pois)]
        );
      }
      await this.pool.query("UPDATE poi_tiles SET fetched_at = now() WHERE tile_key = $1", [key]);
    } catch (error) {
      // Try this tile again in about an hour.
      console.warn("Loading places (OpenStreetMap) failed:", error instanceof Error ? error.message : error);
      await this.pool.query(
        "UPDATE poi_tiles SET fetched_at = now() - $2 * interval '1 day' + interval '1 hour' WHERE tile_key = $1",
        [key, KEEP_DAYS]
      );
    }
    return true;
  }
}

/** At most one Overpass request every 30 seconds. */
export class PoiTileJob {
  private timer: NodeJS.Timeout | undefined;
  private running = false;

  constructor(private readonly pois: Pick<PoiService, "fetchNextTile">, private readonly intervalMilliseconds = 30_000) {}

  start(): void {
    if (this.timer || process.env.OSM_PLACES === "off") return;
    this.timer = setInterval(() => void this.runSafely(), this.intervalMilliseconds);
    this.timer.unref();
  }

  stop(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = undefined;
  }

  private async runSafely(): Promise<void> {
    if (this.running) return;
    this.running = true;
    try {
      await this.pois.fetchNextTile();
    } catch (error) {
      console.error("Place lookup failed", error);
    } finally {
      this.running = false;
    }
  }
}
