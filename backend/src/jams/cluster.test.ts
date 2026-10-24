import assert from "node:assert/strict";
import { test } from "node:test";
import { findJamClusters, type SlowDriver } from "./cluster.js";

function driver(id: string, latitude: number, longitude: number, bearing: number | null = 90, speed = 5): SlowDriver {
  return { userId: id, latitude, longitude, bearingDegrees: bearing, speedKmh: speed };
}

test("three close slow drivers in the same direction form a jam", () => {
  const clusters = findJamClusters([
    driver("a", 47.0, 16.0), driver("b", 47.0, 16.004), driver("c", 47.0, 16.008, null), driver("far", 47.2, 16.0)
  ]);
  assert.equal(clusters.length, 1);
  assert.deepEqual(clusters[0]!.members.map((member) => member.userId).sort(), ["a", "b", "c"]);
  assert.ok(clusters[0]!.lengthMeters >= 500 && clusters[0]!.lengthMeters <= 700);
  assert.equal(clusters[0]!.path.length, 3);
});

test("two drivers or opposite directions are not a jam", () => {
  assert.equal(findJamClusters([driver("a", 47.0, 16.0), driver("b", 47.0, 16.002)]).length, 0);
  assert.equal(findJamClusters([
    driver("a", 47.0, 16.0, 90), driver("b", 47.0, 16.002, 270), driver("c", 47.0, 16.004, 90)
  ]).length, 0);
});

test("path points are coarse", () => {
  const [cluster] = findJamClusters([
    driver("a", 47.00012, 16.00031), driver("b", 47.00049, 16.0041), driver("c", 47.0009, 16.0078)
  ]);
  for (const [latitude, longitude] of cluster!.path) {
    assert.ok(Math.abs(latitude * 1000 - Math.round(latitude * 1000)) < 1e-6);
    assert.ok(Math.abs(longitude * 1000 - Math.round(longitude * 1000)) < 1e-6);
  }
});
