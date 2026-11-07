import assert from "node:assert/strict";
import { test } from "node:test";
import { averageBearing, findJamClusters } from "./cluster.js";

test("the average direction also works across north", () => {
  assert.equal(averageBearing([]), null);
  assert.equal(averageBearing([null, null]), null);
  assert.equal(averageBearing([90, null, 90]), 90);
  const north = averageBearing([350, 10])!;
  assert.ok(north < 0.001 || north > 359.999);
});

test("a detected jam knows its direction", () => {
  const driver = (userId: string, offset: number) => ({
    userId, latitude: 47 + offset, longitude: 16, bearingDegrees: 80, speedKmh: 5
  });
  const [cluster] = findJamClusters([driver("a", 0), driver("b", 0.001), driver("c", 0.002)]);
  assert.equal(Math.round(cluster!.bearingDegrees!), 80);
});
