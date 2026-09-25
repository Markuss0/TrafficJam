import assert from "node:assert/strict";
import { test } from "node:test";
import type { Pool } from "pg";
import { LocationCleanupJob } from "./location-cleanup.js";

test("deletes driver locations older than fifteen minutes", async () => {
  let sql = "";
  const database = {
    async query(statement: string) {
      sql = statement;
      return { rowCount: 2 };
    }
  } as unknown as Pick<Pool, "query">;

  const executed = await new LocationCleanupJob(database).runNow();

  assert.equal(executed, true);
  assert.match(sql, /DELETE FROM current_driver_locations/);
  assert.match(sql, /15 minutes/);
});

test("does not overlap cleanup executions", async () => {
  let releaseQuery: (() => void) | undefined;
  const database = {
    query() {
      return new Promise((resolve) => {
        releaseQuery = () => resolve({ rowCount: 0 });
      });
    }
  } as unknown as Pick<Pool, "query">;
  const cleanup = new LocationCleanupJob(database);

  const first = cleanup.runNow();
  assert.equal(await cleanup.runNow(), false);
  releaseQuery?.();
  assert.equal(await first, true);
});
