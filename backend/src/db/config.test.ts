import assert from "node:assert/strict";
import { test } from "node:test";
import { loadDatabaseConfig } from "./config.js";

test("loads database configuration from environment variables", () => {
  const config = loadDatabaseConfig({
    DB_HOST: "localhost",
    DB_PORT: "5433",
    DB_NAME: "traffic_jam",
    DB_USER: "traffic_jam_app",
    DB_PASSWORD: "secret"
  });

  assert.deepEqual(config, {
    host: "localhost",
    port: 5433,
    database: "traffic_jam",
    user: "traffic_jam_app",
    password: "secret"
  });
});

test("rejects an invalid database port", () => {
  assert.throws(
    () => loadDatabaseConfig({
      DB_PORT: "invalid",
      DB_NAME: "traffic_jam",
      DB_USER: "traffic_jam_app",
      DB_PASSWORD: "secret"
    }),
    /DB_PORT must be an integer/
  );
});
