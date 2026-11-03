import type { Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import { OVERPASS_URL } from "./overpass.js";

/**
 * Road and place names from OpenStreetMap (Overpass API, no key) instead of the phone's geocoder,
 * so no coordinates go to Google for names. Data © OpenStreetMap contributors (ODbL).
 */

/** Bigger roads first: a spot next to a motorway exit belongs to the motorway. */
const ROAD_RANK = [
  "motorway", "trunk", "primary", "secondary", "tertiary", "motorway_link", "trunk_link", "primary_link",
  "secondary_link", "unclassified", "residential", "living_street", "service"
];
const PLACE_RANK = ["city", "town", "village"];

export interface PlaceNames {
  road: string | null;
  place: string | null;
}

interface OverpassElement {
  type: string;
  lat?: number;
  lon?: number;
  tags?: Record<string, string>;
}

/** Ways near the point and towns/villages within 12 km, in one request. */
export function namesQuery(latitude: number, longitude: number, roadRadiusMeters = 80): string {
  const point = `${latitude.toFixed(5)},${longitude.toFixed(5)}`;
  return `[out:json][timeout:20];way(around:${roadRadiusMeters},${point})[highway];out tags 15;` +
    `node(around:12000,${point})[place~"^(city|town|village)$"][name];out 30;`;
}

/** The road's number ("A2") or else its name, and the nearest town or village. */
export function namesFromOverpass(answer: { elements?: OverpassElement[] }, latitude: number, longitude: number): PlaceNames {
  const elements = answer.elements ?? [];
  const roads = elements
    .filter((element) => element.type === "way" && ROAD_RANK.includes(element.tags?.highway ?? ""))
    .map((element) => element.tags!)
    .sort((a, b) => ROAD_RANK.indexOf(a.highway!) - ROAD_RANK.indexOf(b.highway!));
  let road: string | null = null;
  for (const tags of roads) {
    const label = (tags.ref?.split(";")[0] ?? tags.name ?? "").trim();
    if (label) {
      road = label.slice(0, 60);
      break;
    }
  }

  let place: string | null = null;
  let best = Infinity;
  for (const element of elements) {
    if (element.type !== "node" || element.lat === undefined || element.lon === undefined) continue;
    const name = element.tags?.name?.trim();
    const rank = PLACE_RANK.indexOf(element.tags?.place ?? "");
    if (!name || rank < 0) continue;
    // Towns count as a bit closer than villages, so "near Gleisdorf" beats a tiny hamlet next door.
    const score = squaredDistance(latitude, longitude, element.lat, element.lon) * (rank === 2 ? 4 : 1);
    if (score < best) {
      best = score;
      place = name.slice(0, 80);
    }
  }
  return { road, place };
}

function squaredDistance(latA: number, lonA: number, latB: number, lonB: number): number {
  const x = (lonB - lonA) * Math.cos(((latA + latB) / 2) * (Math.PI / 180));
  const y = latB - latA;
  return x * x + y * y;
}

type Fetch = (url: string, init: { method: string; headers: Record<string, string>; body: string; signal: AbortSignal }) =>
  Promise<{ ok: boolean; json(): Promise<unknown> }>;

const USER_AGENT = "TrafficJam-Backend/1.0 (road and place names, cached, few requests)";
/** About 100 m: drivers on the same stretch share one lookup. */
const CELL_DEGREES = 0.001;
const KEEP_DAYS = 30;
/** At most one live lookup for a driver's road every few seconds; otherwise the app shows a neutral name. */
const MIN_GAP_MILLISECONDS = 5_000;

export async function fetchNames(fetchFn: Fetch, url: string, query: string, latitude: number, longitude: number): Promise<PlaceNames> {
  const response = await fetchFn(url, {
    method: "POST",
    headers: { "User-Agent": USER_AGENT, "Content-Type": "application/x-www-form-urlencoded" },
    body: `data=${encodeURIComponent(query)}`,
    signal: AbortSignal.timeout(60_000)
  });
  if (!response.ok) throw new Error("Overpass answered with an error");
  return namesFromOverpass((await response.json()) as { elements?: OverpassElement[] }, latitude, longitude);
}

/** The road at the driver's own position, for the "Trucker <road>" radio channel. */
export class RoadNameService {
  private lastRequestAt = 0;

  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: Pick<AuthOperations, "getProfile">,
    private readonly fetchFn: Fetch = fetch as unknown as Fetch,
    private readonly url = OVERPASS_URL,
    private readonly now: () => number = Date.now
  ) {}

  async ownRoad(accessToken: string): Promise<string | null> {
    const user = await this.auth.getProfile(accessToken);
    const own = await this.pool.query<{ latitude: number; longitude: number }>(
      `SELECT ST_Y(position::geometry)::float8 AS latitude, ST_X(position::geometry)::float8 AS longitude
       FROM current_driver_locations WHERE user_id = $1`,
      [user.id]
    );
    const position = own.rows[0];
    if (!position) return null;
    const cell = `${Math.round(position.latitude / CELL_DEGREES)}:${Math.round(position.longitude / CELL_DEGREES)}`;
    const cached = await this.pool.query<{ road: string | null }>(
      "SELECT road FROM road_names WHERE cell_key = $1 AND fetched_at > now() - $2 * interval '1 day'",
      [cell, KEEP_DAYS]
    );
    if (cached.rows[0]) return cached.rows[0].road;
    if (this.now() - this.lastRequestAt < MIN_GAP_MILLISECONDS) return null;
    this.lastRequestAt = this.now();
    try {
      const { road } = await fetchNames(this.fetchFn, this.url, namesQuery(position.latitude, position.longitude, 60), position.latitude, position.longitude);
      await this.pool.query(
        `INSERT INTO road_names (cell_key, road) VALUES ($1, $2)
         ON CONFLICT (cell_key) DO UPDATE SET road = EXCLUDED.road, fetched_at = now()`,
        [cell, road]
      );
      return road;
    } catch (error) {
      console.warn("Road name lookup (OpenStreetMap) failed:", error instanceof Error ? error.message : error);
      return null;
    }
  }
}
