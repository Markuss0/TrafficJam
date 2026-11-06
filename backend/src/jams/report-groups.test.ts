import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthOperations } from "../auth/types.js";
import { angleDifference, bearingBetween, isReportInviteCandidate } from "./report-groups.js";
import { JamService } from "./service.js";

// Jam going north; 0.01 degrees of latitude are about 1.1 km.
const jam = { latitude: 47, longitude: 16, bearingDegrees: 0 };
const driver = (latitudeOffset: number, bearingDegrees: number | null, slow = false) => ({
  latitude: 47 + latitudeOffset, longitude: 16, bearingDegrees, slow
});

test("angles and directions", () => {
  assert.equal(angleDifference(350, 10), 20);
  assert.equal(angleDifference(0, 180), 180);
  assert.ok(Math.abs(bearingBetween({ latitude: 47, longitude: 16 }, { latitude: 48, longitude: 16 })) < 0.001);
  assert.ok(Math.abs(bearingBetween({ latitude: 48, longitude: 16 }, { latitude: 47, longitude: 16 }) - 180) < 0.001);
});

test("drivers heading to the jam are invited", () => {
  assert.equal(isReportInviteCandidate(jam, driver(-0.01, 5)), true);
});

test("slow drivers going the same way are invited, also just past the place", () => {
  assert.equal(isReportInviteCandidate(jam, driver(0.01, 0, true)), true);
});

test("oncoming traffic, drivers past the jam and far drivers are left out", () => {
  assert.equal(isReportInviteCandidate(jam, driver(0.01, 180)), false);
  assert.equal(isReportInviteCandidate(jam, driver(-0.01, 180, true)), false);
  assert.equal(isReportInviteCandidate(jam, driver(0.01, 0)), false);
  assert.equal(isReportInviteCandidate(jam, driver(-0.03, 0, true)), false);
});

test("without a known direction only drivers at the place or slow ones count", () => {
  assert.equal(isReportInviteCandidate(jam, driver(0.001, null)), true);
  assert.equal(isReportInviteCandidate(jam, driver(-0.01, null)), false);
  assert.equal(isReportInviteCandidate(jam, driver(-0.01, null, true)), true);
  assert.equal(isReportInviteCandidate({ ...jam, bearingDegrees: null }, driver(-0.01, 90, false)), false);
});

function reportPool(options: { existingGroup?: boolean; recentGroup?: boolean }) {
  const statements: string[] = [];
  const pool = {
    query: async (sql: string) => {
      statements.push(sql);
      if (sql.includes("SELECT bearing_degrees FROM traffic_reports")) return { rows: [{ bearing_degrees: 0 }] };
      if (sql.includes("nearest active group")) return { rows: options.existingGroup ? [{ id: "g0", name: "Stau", road: null, place_name: null }] : [] };
      if (sql.includes("WHERE created_by = $1")) return { rowCount: options.recentGroup ? 1 : 0, rows: [] };
      if (sql.includes("COALESCE(nickname, username)")) return { rows: [{ username: "Lena" }] };
      if (sql.includes("INSERT INTO jam_groups")) return { rows: [{ id: "g1", name: "Stau", road: null, place_name: null }] };
      if (sql.includes("INSERT INTO jam_group_messages")) return { rows: [{ id: "m1", created_at: new Date() }] };
      return { rows: [] };
    }
  };
  const service = new JamService(pool as never, {} as AuthOperations, undefined, undefined, 10);
  return { service, statements };
}

const report = { reportId: "r1", latitude: 47, longitude: 16, reporterUserId: "u1" };

test("a jam report opens a group with the reporter as member", async () => {
  const { service, statements } = reportPool({});
  await service.openGroupForReport(report);
  assert.ok(statements.some((sql) => sql.includes("INSERT INTO jam_groups")));
  assert.ok(statements.some((sql) => sql.includes("INSERT INTO jam_group_members")));
});

test("a group nearby gets the report instead of a second group", async () => {
  const { service, statements } = reportPool({ existingGroup: true });
  await service.openGroupForReport(report);
  assert.ok(!statements.some((sql) => sql.includes("INSERT INTO jam_groups")));
  assert.ok(statements.some((sql) => sql.includes("SET source_report_id")));
});

test("a driver opens at most one group in the time limit", async () => {
  const { service, statements } = reportPool({ recentGroup: true });
  await service.openGroupForReport(report);
  assert.ok(!statements.some((sql) => sql.includes("INSERT INTO jam_groups")));
});
