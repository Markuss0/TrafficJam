import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import type { AddressInfo } from "node:net";
import { createApp } from "../app.js";
import { createDatabasePool } from "../db/pool.js";
import { AuthService } from "./service.js";

const pool = createDatabasePool();
const server = createApp({ auth: new AuthService(pool) });
let createdUserId: string | undefined;
let createdOtherUserId: string | undefined;

try {
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address() as AddressInfo;
  const baseUrl = `http://127.0.0.1:${address.port}`;
  const suffix = randomUUID().replaceAll("-", "").slice(0, 12);
  const password = `Smoke-test-${suffix}!`;

  const registration = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: `smoke-${suffix}@example.invalid`,
      username: `smoke_${suffix}`,
      password,
      ageConfirmed: true
    })
  });
  assert.equal(registration.status, 201);
  const auth = await registration.json() as {
    user: { id: string };
    accessToken: string;
  };
  createdUserId = auth.user.id;
  const authorization = { authorization: `Bearer ${auth.accessToken}` };

  const duplicateEmail = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: `smoke-${suffix}@example.invalid`,
      username: `other_${suffix}`,
      password,
      ageConfirmed: true
    })
  });
  assert.equal(duplicateEmail.status, 409);
  assert.equal((await duplicateEmail.json() as { field: string }).field, "email");

  const duplicateUsername = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: `other-${suffix}@example.invalid`,
      username: `smoke_${suffix}`,
      password,
      ageConfirmed: true
    })
  });
  assert.equal(duplicateUsername.status, 409);
  assert.equal((await duplicateUsername.json() as { field: string }).field, "username");

  const imageBytes = Buffer.from([0xff, 0xd8, 0xff, 0xd9]);
  const imageUpload = await fetch(`${baseUrl}/me/profile-image`, {
    method: "PUT",
    headers: { ...authorization, "content-type": "image/jpeg" },
    body: imageBytes
  });
  assert.equal(imageUpload.status, 204);

  const storedImage = await fetch(`${baseUrl}/me/profile-image`, { headers: authorization });
  assert.equal(storedImage.status, 200);
  assert.equal(storedImage.headers.get("content-type"), "image/jpeg");
  assert.deepEqual(Buffer.from(await storedImage.arrayBuffer()), imageBytes);

  const imageDelete = await fetch(`${baseUrl}/me/profile-image`, {
    method: "DELETE",
    headers: authorization
  });
  assert.equal(imageDelete.status, 204);

  const locationUpdate = await fetch(`${baseUrl}/me/location`, {
    method: "PUT",
    headers: { ...authorization, "content-type": "application/json" },
    body: JSON.stringify({
      latitude: 48.2082,
      longitude: 16.3738,
      accuracyMeters: 8,
      speedMetersPerSecond: 12,
      bearingDegrees: 90,
      motionState: "driving",
      measuredAt: new Date().toISOString()
    })
  });
  assert.equal(locationUpdate.status, 204);
  const storedLocation = await pool.query<{ count: string }>(
    "SELECT count(*)::text AS count FROM current_driver_locations WHERE user_id = $1",
    [createdUserId]
  );
  assert.equal(storedLocation.rows[0]?.count, "1");

  const otherRegistration = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: `nearby-${suffix}@example.invalid`,
      username: `nearby_${suffix}`,
      password,
      ageConfirmed: true
    })
  });
  assert.equal(otherRegistration.status, 201);
  const otherAuth = await otherRegistration.json() as {
    user: { id: string };
    accessToken: string;
  };
  createdOtherUserId = otherAuth.user.id;
  const otherAuthorization = { authorization: `Bearer ${otherAuth.accessToken}` };

  const updateOtherLocation = async (
    bearingDegrees: number | undefined,
    motionState: "stationary" | "driving" = "driving",
    accuracyMeters = 8
  ) => fetch(`${baseUrl}/me/location`, {
    method: "PUT",
    headers: { ...otherAuthorization, "content-type": "application/json" },
    body: JSON.stringify({
      latitude: 48.2082,
      longitude: 16.3750,
      accuracyMeters,
      speedMetersPerSecond: 12,
      ...(bearingDegrees === undefined ? {} : { bearingDegrees }),
      motionState,
      measuredAt: new Date().toISOString()
    })
  });

  assert.equal((await updateOtherLocation(270)).status, 204);
  const opposingTraffic = await fetch(`${baseUrl}/nearby-drivers`, { headers: authorization });
  assert.equal(opposingTraffic.status, 200);
  assert.equal((await opposingTraffic.json() as { drivers: unknown[] }).drivers.length, 0);

  assert.equal((await updateOtherLocation(270, "stationary")).status, 204);
  const stationaryTraffic = await fetch(`${baseUrl}/nearby-drivers`, { headers: authorization });
  assert.equal(stationaryTraffic.status, 200);
  assert.equal((await stationaryTraffic.json() as { drivers: unknown[] }).drivers.length, 1);

  assert.equal((await updateOtherLocation(undefined)).status, 204);
  const uncertainDirection = await fetch(`${baseUrl}/nearby-drivers`, { headers: authorization });
  assert.equal(uncertainDirection.status, 200);
  assert.equal((await uncertainDirection.json() as { drivers: unknown[] }).drivers.length, 1);

  assert.equal((await updateOtherLocation(270, "driving", 80)).status, 204);
  const coarseDirection = await fetch(`${baseUrl}/nearby-drivers`, { headers: authorization });
  assert.equal(coarseDirection.status, 200);
  assert.equal((await coarseDirection.json() as { drivers: unknown[] }).drivers.length, 1);

  assert.equal((await updateOtherLocation(95)).status, 204);
  const sameDirection = await fetch(`${baseUrl}/nearby-drivers`, { headers: authorization });
  assert.equal(sameDirection.status, 200);
  const nearbyDrivers = (await sameDirection.json() as {
    drivers: Array<{ id: string; approximateDistanceMeters: number }>;
  }).drivers;
  assert.equal(nearbyDrivers.length, 1);
  assert.equal(nearbyDrivers[0]?.id, createdOtherUserId);
  assert.ok((nearbyDrivers[0]?.approximateDistanceMeters ?? 0) > 0);

  const messageRequest = await fetch(`${baseUrl}/message-requests`, {
    method: "POST",
    headers: { ...authorization, "content-type": "application/json" },
    body: JSON.stringify({ recipientUserId: createdOtherUserId })
  });
  assert.equal(messageRequest.status, 201);
  const storedRequest = await messageRequest.json() as {
    request: { recipientUserId: string; status: string };
  };
  assert.equal(storedRequest.request.recipientUserId, createdOtherUserId);
  assert.equal(storedRequest.request.status, "pending");

  const duplicateRequest = await fetch(`${baseUrl}/message-requests`, {
    method: "POST",
    headers: { ...authorization, "content-type": "application/json" },
    body: JSON.stringify({ recipientUserId: createdOtherUserId })
  });
  assert.equal(duplicateRequest.status, 409);

  await pool.query(
    "UPDATE current_driver_locations SET updated_at = now() - interval '2 minutes' WHERE user_id = $1",
    [createdUserId]
  );
  const staleRequester = await fetch(`${baseUrl}/nearby-drivers`, { headers: authorization });
  assert.equal(staleRequester.status, 200);
  assert.equal((await staleRequester.json() as { drivers: unknown[] }).drivers.length, 0);

  const profile = await fetch(`${baseUrl}/me`, { headers: authorization });
  assert.equal(profile.status, 200);

  const update = await fetch(`${baseUrl}/me`, {
    method: "PATCH",
    headers: { ...authorization, "content-type": "application/json" },
    body: JSON.stringify({ visibilityEnabled: false, nearbyRadiusMeters: 1000 })
  });
  assert.equal(update.status, 200);
  const updated = await update.json() as {
    user: { visibilityEnabled: boolean; nearbyRadiusMeters: number };
  };
  assert.equal(updated.user.visibilityEnabled, false);
  assert.equal(updated.user.nearbyRadiusMeters, 1000);

  const logout = await fetch(`${baseUrl}/auth/logout`, {
    method: "POST",
    headers: authorization
  });
  assert.equal(logout.status, 204);

  const rejectedProfile = await fetch(`${baseUrl}/me`, { headers: authorization });
  assert.equal(rejectedProfile.status, 401);
  console.log("Authentication smoke test passed");
} finally {
  if (createdOtherUserId) {
    await pool.query("DELETE FROM users WHERE id = $1", [createdOtherUserId]);
  }
  if (createdUserId) {
    await pool.query("DELETE FROM users WHERE id = $1", [createdUserId]);
  }
  await new Promise<void>((resolve) => server.close(() => resolve()));
  await pool.end();
}
