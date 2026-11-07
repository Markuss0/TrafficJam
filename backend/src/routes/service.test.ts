import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { RealtimeEventBus, type RouteJamEvent } from "../realtime/events.js";
import { isRouteActive, isValidTimeZone, MAX_ROUTES_PER_USER, RouteService, TooManyRoutesError } from "./service.js";

const MONDAY = 1, TUESDAY = 2;
// 2030-01-07 is a Monday. Vienna is UTC+1 in January.
const at = (time: string, day = "07") => new Date(`2030-01-${day}T${time}:00+01:00`);
const route = (days: number | null, fromMinute: number | null = null, toMinute: number | null = null) =>
  ({ days, fromMinute, toMinute, timeZone: "Europe/Vienna" });

test("time zones are checked", () => {
  assert.equal(isValidTimeZone("Europe/Vienna"), true);
  assert.equal(isValidTimeZone("Mars/Base"), false);
});

test("without limits a route is always in use", () => {
  assert.equal(isRouteActive(route(null), at("03:00")), true);
});

test("days and time window are respected in the driver's time zone", () => {
  assert.equal(isRouteActive(route(MONDAY), at("12:00")), true);
  assert.equal(isRouteActive(route(TUESDAY), at("12:00")), false);
  assert.equal(isRouteActive(route(null, 7 * 60, 9 * 60), at("08:00")), true);
  assert.equal(isRouteActive(route(null, 7 * 60, 9 * 60), at("09:01")), false);
  assert.equal(isRouteActive(route(MONDAY, 7 * 60, 9 * 60), at("08:00", "08")), false);
});

test("a window over midnight belongs to the day it started on", () => {
  const night = route(MONDAY, 22 * 60, 2 * 60);
  assert.equal(isRouteActive(night, at("23:00")), true);
  assert.equal(isRouteActive(night, at("01:00", "08")), true);
  assert.equal(isRouteActive(night, at("01:00")), false);
  assert.equal(isRouteActive(night, at("12:00")), false);
});

const auth = { getProfile: async () => ({ id: "u1", displayName: "Lena" }) as AuthenticatedUser } as unknown as AuthOperations;
const start = { latitude: 47, longitude: 16 };

test("the number of routes is limited and positions are stored coarsely", async () => {
  const inserts: unknown[][] = [];
  let count = MAX_ROUTES_PER_USER - 1;
  const pool = {
    query: async (sql: string, values: unknown[]) => {
      if (sql.includes("count(*)")) return { rows: [{ count }] };
      if (sql.includes("INSERT INTO user_routes")) inserts.push(values);
      return { rows: [] };
    }
  };
  const service = new RouteService(pool as never, auth);
  const input = { name: "Arbeit", start: { latitude: 47.12345, longitude: 16.98765 }, end: start, days: null, fromMinute: null, toMinute: null, timeZone: "UTC" };
  await service.createRoute("t", input);
  assert.equal(inserts[0]![2], 16.988);
  assert.equal(inserts[0]![3], 47.123);
  count = MAX_ROUTES_PER_USER;
  await assert.rejects(service.createRoute("t", input), TooManyRoutesError);
});

test("an alert goes out once and only while the route is in use", async () => {
  const rows = [
    { id: "r1", user_id: "u1", name: "Arbeit", start_latitude: 47, start_longitude: 16, end_latitude: 47, end_longitude: 16, days: null, from_minute: null, to_minute: null, time_zone: "UTC", group_id: "g1", road: "A2", place_name: "Graz" },
    { id: "r2", user_id: "u1", name: "Nie", start_latitude: 47, start_longitude: 16, end_latitude: 47, end_longitude: 16, days: TUESDAY, from_minute: null, to_minute: null, time_zone: "Europe/Vienna", group_id: "g1", road: "A2", place_name: "Graz" }
  ];
  const alerts = new Set<string>();
  const pool = {
    query: async (sql: string, values: string[]) => {
      if (sql.includes("INSERT INTO route_jam_alerts")) {
        const key = values.join();
        const fresh = !alerts.has(key);
        alerts.add(key);
        return { rowCount: fresh ? 1 : 0, rows: [] };
      }
      return { rows };
    }
  };
  const events = new RealtimeEventBus();
  const sent: RouteJamEvent[] = [];
  events.onRouteJam((event) => sent.push(event));
  const service = new RouteService(pool as never, auth, events);
  await service.sendAlerts(at("12:00"));
  await service.sendAlerts(at("12:00"));
  assert.deepEqual(sent.map((event) => event.routeName), ["Arbeit"]);
});
