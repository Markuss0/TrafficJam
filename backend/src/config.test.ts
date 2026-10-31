import assert from "node:assert/strict";
import { test } from "node:test";
import { loadServerConfig } from "./config.js";

test("listens only locally by default", () => {
  assert.deepEqual(loadServerConfig({}), { host: "127.0.0.1", port: 3000 });
});

test("listens on all interfaces with Railway's port", () => {
  assert.deepEqual(loadServerConfig({ RAILWAY_ENVIRONMENT_ID: "abc", PORT: "8080" }), {
    host: "0.0.0.0",
    port: 8080
  });
});

test("an explicit HOST wins", () => {
  assert.equal(loadServerConfig({ RAILWAY_ENVIRONMENT_ID: "abc", HOST: "127.0.0.1" }).host, "127.0.0.1");
});
