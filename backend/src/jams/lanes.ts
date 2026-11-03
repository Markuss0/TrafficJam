import type { Pool } from "pg";
import { namesFromOverpass, namesQuery, type PlaceNames } from "../places/names.js";

/**
 * Lanes of the road a jam is on, from OpenStreetMap via the public Overpass API (no key).
 * Usage policy: at most one request per minute, every answer is stored on the jam group,
 * and the requests name this app in the User-Agent. Data © OpenStreetMap contributors (ODbL);
 * the app names the source where the estimate is shown.
 */
export { OVERPASS_URL } from "../places/overpass.js";
import { OVERPASS_URL } from "../places/overpass.js";
const USER_AGENT = "TrafficJam-Backend/1.0 (jam size estimate, one request per minute at most)";
const LOOKUP_INTERVAL_MILLISECONDS = 60_000;
/** Unknown lanes are asked again after this time (e.g. the jam moved onto another road). */
const RETRY_UNKNOWN_HOURS = 6;
const SEARCH_RADIUS_METERS = 60;

/** Bigger roads first: a jam next to a motorway exit is on the motorway. */
const ROAD_RANK = ["motorway", "trunk", "primary", "secondary", "motorway_link", "trunk_link", "tertiary"];

interface OverpassWay {
  tags?: Record<string, string>;
}

/** Lanes in one direction of the most important road in the answer, or null when unknown. */
export function lanesFromOverpass(answer: { elements?: OverpassWay[] }): number | null {
  const ways = (answer.elements ?? [])
    .map((way) => way.tags ?? {})
    .filter((tags) => ROAD_RANK.includes(tags.highway ?? ""))
    .sort((a, b) => ROAD_RANK.indexOf(a.highway!) - ROAD_RANK.indexOf(b.highway!));
  for (const tags of ways) {
    const lanes = lanesOneDirection(tags);
    if (lanes !== null) return lanes;
  }
  return null;
}

function lanesOneDirection(tags: Record<string, string>): number | null {
  const number = (value: string | undefined) => {
    const parsed = Number.parseInt(value ?? "", 10);
    return Number.isInteger(parsed) && parsed >= 1 && parsed <= 8 ? parsed : null;
  };
  // A jam is in one direction: motorways are mapped per direction, other roads count both.
  const oneway = tags.oneway === "yes" || tags.highway === "motorway" || tags.highway?.endsWith("_link");
  if (oneway) return number(tags.lanes);
  const forward = number(tags["lanes:forward"]);
  if (forward !== null) return forward;
  const total = number(tags.lanes);
  return total === null ? null : Math.max(1, Math.ceil(total / 2));
}

export function overpassQuery(latitude: number, longitude: number): string {
  return `[out:json][timeout:10];way(around:${SEARCH_RADIUS_METERS},${latitude.toFixed(5)},${longitude.toFixed(5)})[highway][lanes];out tags 10;`;
}

type Fetch = (url: string, init: { method: string; headers: Record<string, string>; body: string; signal: AbortSignal }) =>
  Promise<{ ok: boolean; json(): Promise<unknown> }>;

/** Fills in the lanes of one jam group per run; failures leave it for the next run. */
export class JamLanesService {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly fetchFn: Fetch = fetch as unknown as Fetch,
    private readonly url = OVERPASS_URL
  ) {}

  async fillNextGroup(): Promise<boolean> {
    const next = await this.pool.query<{ id: string; latitude: number; longitude: number }>(
      `SELECT id, ST_Y(center::geometry)::float8 AS latitude, ST_X(center::geometry)::float8 AS longitude
       FROM jam_groups
       WHERE below_threshold_since IS NULL
         AND (lanes_checked_at IS NULL
              OR (lanes IS NULL AND lanes_checked_at <= now() - $1 * interval '1 hour'))
       ORDER BY lanes_checked_at NULLS FIRST, started_at
       LIMIT 1`,
      [RETRY_UNKNOWN_HOURS]
    );
    const group = next.rows[0];
    if (!group) return false;

    let lanes: number | null = null;
    let names: PlaceNames = { road: null, place: null };
    try {
      // One request for lanes, road name ("A2") and the nearest town – instead of the phone's geocoder.
      const response = await this.fetchFn(this.url, {
        method: "POST",
        headers: { "User-Agent": USER_AGENT, "Content-Type": "application/x-www-form-urlencoded" },
        body: `data=${encodeURIComponent(namesQuery(group.latitude, group.longitude, 60))}`,
        // The public server can take half a minute when busy.
        signal: AbortSignal.timeout(60_000)
      });
      if (!response.ok) throw new Error("Overpass answered with an error");
      const answer = (await response.json()) as { elements?: Array<OverpassWay & { type: string; lat?: number; lon?: number }> };
      lanes = lanesFromOverpass(answer);
      names = namesFromOverpass(answer, group.latitude, group.longitude);
    } catch (error) {
      // Busy or offline: marked as checked, asked again after the retry time.
      console.warn("Lane lookup (OpenStreetMap) failed:", error instanceof Error ? error.message : error);
    }
    await this.pool.query(
      "UPDATE jam_groups SET lanes = $2, road = $3, place_name = $4, lanes_checked_at = now() WHERE id = $1",
      [group.id, lanes, names.road, names.place]
    );
    return true;
  }
}

/** One lookup per minute at most, as the Overpass usage policy asks. */
export class JamLanesJob {
  private timer: NodeJS.Timeout | undefined;
  private running = false;

  constructor(
    private readonly lanes: Pick<JamLanesService, "fillNextGroup">,
    private readonly intervalMilliseconds = LOOKUP_INTERVAL_MILLISECONDS
  ) {}

  start(): void {
    if (this.timer || process.env.OSM_LANES === "off") return;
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
      await this.lanes.fillNextGroup();
    } catch (error) {
      console.error("Lane lookup failed", error);
    } finally {
      this.running = false;
    }
  }
}
