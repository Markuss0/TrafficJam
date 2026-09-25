import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import type { AddressInfo } from "node:net";
import { createApp } from "../app.js";
import { createDatabasePool } from "../db/pool.js";
import { AuthService } from "./service.js";

const pool = createDatabasePool();
const server = createApp({ auth: new AuthService(pool) });
let createdUserId: string | undefined;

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
      password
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
      password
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
      password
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
  if (createdUserId) {
    await pool.query("DELETE FROM users WHERE id = $1", [createdUserId]);
  }
  await new Promise<void>((resolve) => server.close(() => resolve()));
  await pool.end();
}
