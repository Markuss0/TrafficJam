import type { Pool } from "pg";
import type { AuthOperations } from "../auth/types.js";
import { NotFoundError } from "../chat/types.js";
import { JAM_ACTIVE_SQL } from "../jams/closing.js";
import { coarse } from "../jams/cluster.js";
import type { RealtimeEventBus } from "../realtime/events.js";

export const MAX_ROUTES_PER_USER = 5;
/**
 * Without a routing service the route is the straight line from start to destination, with this
 * much room on both sides. Good for most commutes, a road with a wide bend can fall outside it.
 */
export const ROUTE_CORRIDOR_METERS = 3_000;
const ALERT_INTERVAL_MILLISECONDS = 60_000;

export interface RouteInput {
  name: string;
  start: { latitude: number; longitude: number };
  end: { latitude: number; longitude: number };
  days: number | null;
  fromMinute: number | null;
  toMinute: number | null;
  timeZone: string;
}

export interface RouteView extends RouteInput {
  id: string;
  /** Jams on the route right now. */
  jams: Array<{ groupId: string; road: string | null; placeName: string | null }>;
}

/** The driver already has this many routes. */
export class TooManyRoutesError extends Error {}

const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

export function isValidTimeZone(zone: string): boolean {
  try {
    new Intl.DateTimeFormat("en", { timeZone: zone });
    return true;
  } catch {
    return false;
  }
}

/** Is the route in use now? Without days or time it always is; a window can go over midnight. */
export function isRouteActive(
  route: { days: number | null; fromMinute: number | null; toMinute: number | null; timeZone: string },
  now: Date = new Date()
): boolean {
  const parts = new Intl.DateTimeFormat("en-GB", {
    timeZone: route.timeZone, weekday: "short", hour: "2-digit", minute: "2-digit", hourCycle: "h23"
  }).formatToParts(now);
  const value = (type: string) => parts.find((part) => part.type === type)?.value ?? "";
  const minute = Number(value("hour")) * 60 + Number(value("minute"));
  const day = WEEKDAYS.indexOf(value("weekday"));
  if (route.fromMinute !== null && route.toMinute !== null) {
    const overMidnight = route.fromMinute > route.toMinute;
    const inWindow = overMidnight
      ? minute >= route.fromMinute || minute <= route.toMinute
      : minute >= route.fromMinute && minute <= route.toMinute;
    if (!inWindow) return false;
    // After midnight the window still belongs to the day it started on.
    if (route.days !== null && overMidnight && minute <= route.toMinute) return (route.days & (1 << ((day + 6) % 7))) !== 0;
  }
  return route.days === null || (route.days & (1 << day)) !== 0;
}

interface RouteRow {
  id: string;
  user_id: string;
  name: string;
  start_latitude: number;
  start_longitude: number;
  end_latitude: number;
  end_longitude: number;
  days: number | null;
  from_minute: number | null;
  to_minute: number | null;
  time_zone: string;
}

const ROUTE_COLUMNS = `r.id, r.user_id, r.name,
  ST_Y(r.start_point::geometry)::float8 AS start_latitude, ST_X(r.start_point::geometry)::float8 AS start_longitude,
  ST_Y(r.end_point::geometry)::float8 AS end_latitude, ST_X(r.end_point::geometry)::float8 AS end_longitude,
  r.days, r.from_minute, r.to_minute, r.time_zone`;

const ON_ROUTE_SQL = `ST_DWithin(
  ST_MakeLine(r.start_point::geometry, r.end_point::geometry)::geography, g.center, ${ROUTE_CORRIDOR_METERS})`;

function toInput(row: RouteRow): RouteInput {
  return {
    name: row.name,
    start: { latitude: row.start_latitude, longitude: row.start_longitude },
    end: { latitude: row.end_latitude, longitude: row.end_longitude },
    days: row.days,
    fromMinute: row.from_minute,
    toMinute: row.to_minute,
    timeZone: row.time_zone
  };
}

export class RouteService {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus
  ) {}

  async listRoutes(accessToken: string): Promise<RouteView[]> {
    const user = await this.auth.getProfile(accessToken);
    const routes = await this.pool.query<RouteRow>(
      `SELECT ${ROUTE_COLUMNS} FROM user_routes r WHERE r.user_id = $1 ORDER BY r.created_at`,
      [user.id]
    );
    const jams = await this.pool.query<{ route_id: string; group_id: string; road: string | null; place_name: string | null }>(
      `SELECT r.id AS route_id, g.id AS group_id, g.road, g.place_name
       FROM user_routes r JOIN jam_groups g ON g.dissolved_at IS NULL AND ${JAM_ACTIVE_SQL} AND ${ON_ROUTE_SQL}
       WHERE r.user_id = $1`,
      [user.id]
    );
    return routes.rows.map((row) => ({
      id: row.id,
      ...toInput(row),
      jams: jams.rows
        .filter((jam) => jam.route_id === row.id)
        .map((jam) => ({ groupId: jam.group_id, road: jam.road, placeName: jam.place_name }))
    }));
  }

  async createRoute(accessToken: string, input: RouteInput): Promise<RouteView[]> {
    const user = await this.auth.getProfile(accessToken);
    const count = await this.pool.query<{ count: number }>(
      "SELECT count(*)::int AS count FROM user_routes WHERE user_id = $1",
      [user.id]
    );
    if (count.rows[0]!.count >= MAX_ROUTES_PER_USER) throw new TooManyRoutesError("Too many routes");
    await this.pool.query(
      `INSERT INTO user_routes (user_id, name, start_point, end_point, days, from_minute, to_minute, time_zone)
       VALUES ($1, $2, ST_SetSRID(ST_MakePoint($3, $4), 4326)::geography, ST_SetSRID(ST_MakePoint($5, $6), 4326)::geography, $7, $8, $9, $10)`,
      [
        user.id, input.name,
        coarse(input.start.longitude), coarse(input.start.latitude),
        coarse(input.end.longitude), coarse(input.end.latitude),
        input.days, input.fromMinute, input.toMinute, input.timeZone
      ]
    );
    return this.listRoutes(accessToken);
  }

  async deleteRoute(accessToken: string, routeId: string): Promise<void> {
    const user = await this.auth.getProfile(accessToken);
    const deleted = await this.pool.query("DELETE FROM user_routes WHERE id = $1 AND user_id = $2", [routeId, user.id]);
    if (!deleted.rowCount) throw new NotFoundError("Route not found");
  }

  /** Tells drivers once per route and jam, in the time their route is in use. Not when already in that group. */
  async sendAlerts(now: Date = new Date()): Promise<void> {
    const found = await this.pool.query<RouteRow & { group_id: string; road: string | null; place_name: string | null }>(
      `SELECT ${ROUTE_COLUMNS}, g.id AS group_id, g.road, g.place_name
       FROM user_routes r JOIN jam_groups g ON g.dissolved_at IS NULL AND ${JAM_ACTIVE_SQL} AND ${ON_ROUTE_SQL}
       WHERE NOT EXISTS (SELECT 1 FROM route_jam_alerts a WHERE a.route_id = r.id AND a.group_id = g.id)
         AND NOT EXISTS (SELECT 1 FROM jam_group_members m WHERE m.group_id = g.id AND m.user_id = r.user_id AND m.left_at IS NULL)`
    );
    for (const row of found.rows) {
      if (!isRouteActive(toInput(row), now)) continue;
      const stored = await this.pool.query(
        "INSERT INTO route_jam_alerts (route_id, group_id) VALUES ($1, $2) ON CONFLICT (route_id, group_id) DO NOTHING",
        [row.id, row.group_id]
      );
      if (!stored.rowCount) continue;
      this.realtimeEvents?.publishRouteJam({
        userId: row.user_id, routeName: row.name, groupId: row.group_id, road: row.road, placeName: row.place_name
      });
    }
  }
}

/** Checks the saved routes regularly; overlapping runs are skipped. */
export class RouteAlertJob {
  private timer: NodeJS.Timeout | undefined;
  private running = false;

  constructor(private readonly routes: Pick<RouteService, "sendAlerts">) {}

  start(): void {
    if (this.timer) return;
    this.timer = setInterval(() => void this.runSafely(), ALERT_INTERVAL_MILLISECONDS);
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
      await this.routes.sendAlerts();
    } catch (error) {
      console.error("Route alerts failed", error);
    } finally {
      this.running = false;
    }
  }
}
