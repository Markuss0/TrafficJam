import assert from "node:assert/strict";
import { test } from "node:test";
import type { Pool } from "pg";
import type { AuthOperations, AuthenticatedUser } from "../auth/types.js";
import { TrafficReportService } from "./service.js";
import { ReportTooFarError } from "./types.js";

const user = { id: "user-1", username: "Driver", displayName: "Driver" } as AuthenticatedUser;
const auth = { getProfile: async () => user } as unknown as AuthOperations;

test("a report pin more than 2 km from the reporter is rejected before anything is stored", async () => {
  const queries: string[] = [];
  const pool = {
    query: async (sql: string) => {
      queries.push(sql);
      return { rows: [{ latitude: 47.0, longitude: 15.0, bearing_degrees: 90 }] };
    }
  } as unknown as Pool;
  const service = new TrafficReportService(pool, auth);

  await assert.rejects(
    service.createReport("token", { type: "hazard", text: null, position: { latitude: 47.03, longitude: 15.0 } }),
    ReportTooFarError
  );
  assert.equal(queries.length, 1);
  assert.doesNotMatch(queries[0]!, /INSERT/);
});
