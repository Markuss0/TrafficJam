import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import type { AddressInfo } from "node:net";
import {
  RegistrationConflictError,
  type AuthOperations,
  type RegisterInput
} from "./auth/types.js";
import { createApp } from "./app.js";

let receivedRegistration: RegisterInput | undefined;
let registrationConflict: "email" | "username" | undefined;
const auth: AuthOperations = {
  async register(input) {
    if (registrationConflict) throw new RegistrationConflictError(registrationConflict);
    receivedRegistration = input;
    return {
      user: {
        id: "user-1",
        email: input.email,
        username: input.username,
        visibilityEnabled: true,
        nearbyRadiusMeters: 500
      },
      accessToken: "test-token",
      expiresAt: "2030-01-01T00:00:00.000Z"
    };
  },
  async login(input) {
    return {
      user: {
        id: "user-1",
        email: input.email,
        username: "TestDriver",
        visibilityEnabled: true,
        nearbyRadiusMeters: 500
      },
      accessToken: "test-token",
      expiresAt: "2030-01-01T00:00:00.000Z"
    };
  },
  async getProfile() {
    return {
      id: "user-1",
      email: "driver@example.com",
      username: "TestDriver",
      visibilityEnabled: true,
      nearbyRadiusMeters: 500
    };
  },
  async updateProfile(_token, input) {
    return {
      id: "user-1",
      email: "driver@example.com",
      username: input.username ?? "TestDriver",
      visibilityEnabled: input.visibilityEnabled ?? true,
      nearbyRadiusMeters: input.nearbyRadiusMeters ?? 500
    };
  },
  async getProfileImage() {
    return null;
  },
  async updateProfileImage() {
    return;
  },
  async deleteProfileImage() {
    return;
  },
  async updateLocation() {
    return;
  },
  async deleteLocation() {
    return;
  },
  async getNearbyDrivers() {
    return [{
      id: "user-2",
      username: "NearbyDriver",
      latitude: 48.208,
      longitude: 16.374,
      approximateDistanceMeters: 100,
      bearingDegrees: 90,
      motionState: "driving",
      updatedAt: "2030-01-01T00:00:00.000Z"
    }];
  },
  async sendMessageRequest(_token, recipientUserId) {
    return {
      id: "11111111-1111-4111-8111-111111111111",
      recipientUserId,
      status: "pending",
      createdAt: "2030-01-01T00:00:00.000Z"
    };
  },
  async registerPushToken() {
    return;
  },
  async deletePushToken() {
    return;
  },
  async logout() {
    return;
  }
};
const server = createApp({ auth });
let baseUrl = "";

before(async () => {
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address() as AddressInfo;
  baseUrl = `http://127.0.0.1:${address.port}`;
});

after(async () => {
  await new Promise<void>((resolve, reject) => {
    server.close((error) => error ? reject(error) : resolve());
  });
});

test("GET /health reports that the backend is available", async () => {
  const response = await fetch(`${baseUrl}/health`);

  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { status: "ok" });
});

test("unknown routes return 404", async () => {
  const response = await fetch(`${baseUrl}/unknown`);

  assert.equal(response.status, 404);
  assert.deepEqual(await response.json(), { error: "Not found" });
});

test("POST /auth/register validates and forwards registration data", async () => {
  const response = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: " Driver@Example.com ",
      username: " TestDriver ",
      password: "a secure password"
    })
  });

  assert.equal(response.status, 201);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(receivedRegistration, {
    email: "driver@example.com",
    username: "TestDriver",
    password: "a secure password"
  });
  const body = await response.json() as { accessToken: string };
  assert.equal(body.accessToken, "test-token");
});

test("POST /auth/register rejects short passwords", async () => {
  const response = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: "driver@example.com",
      username: "TestDriver",
      password: "short7!"
    })
  });

  assert.equal(response.status, 400);
});

for (const field of ["email", "username"] as const) {
  test(`POST /auth/register identifies a conflicting ${field}`, async () => {
    registrationConflict = field;
    try {
      const response = await fetch(`${baseUrl}/auth/register`, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({
          email: "driver@example.com",
          username: "TestDriver",
          password: "secure12"
        })
      });

      assert.equal(response.status, 409);
      assert.equal((await response.json() as { field: string }).field, field);
    } finally {
      registrationConflict = undefined;
    }
  });
}

test("auth rate limit responds with 429 and Retry-After", async () => {
  for (let attempt = 0; attempt < 7; attempt++) {
    const response = await fetch(`${baseUrl}/auth/register`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        email: `driver${attempt}@example.com`,
        username: `Driver${attempt}`,
        password: "secure12"
      })
    });
    assert.equal(response.status, 201);
  }

  const blocked = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: "blocked@example.com",
      username: "BlockedDriver",
      password: "secure12"
    })
  });
  assert.equal(blocked.status, 429);
  assert.ok(Number(blocked.headers.get("retry-after")) > 0);
});

test("GET /me requires a bearer token", async () => {
  const response = await fetch(`${baseUrl}/me`);

  assert.equal(response.status, 401);
});

test("PATCH /me updates visibility for an authenticated user", async () => {
  const response = await fetch(`${baseUrl}/me`, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${"a".repeat(43)}`,
      "content-type": "application/json"
    },
    body: JSON.stringify({ visibilityEnabled: false })
  });

  assert.equal(response.status, 200);
  const body = await response.json() as { user: { visibilityEnabled: boolean } };
  assert.equal(body.user.visibilityEnabled, false);
});

test("GET /nearby-drivers returns only the service result", async () => {
  const response = await fetch(`${baseUrl}/nearby-drivers`, {
    headers: { authorization: `Bearer ${"a".repeat(43)}` }
  });

  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  const body = await response.json() as { drivers: Array<{ username: string }> };
  assert.deepEqual(body.drivers.map((driver) => driver.username), ["NearbyDriver"]);
});

test("POST /message-requests creates an authenticated request", async () => {
  const recipientUserId = "22222222-2222-4222-8222-222222222222";
  const response = await fetch(`${baseUrl}/message-requests`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${"a".repeat(43)}`,
      "content-type": "application/json"
    },
    body: JSON.stringify({ recipientUserId })
  });

  assert.equal(response.status, 201);
  assert.equal(response.headers.get("cache-control"), "no-store");
  const body = await response.json() as { request: { recipientUserId: string; status: string } };
  assert.equal(body.request.recipientUserId, recipientUserId);
  assert.equal(body.request.status, "pending");
});

test("POST /message-requests rejects an invalid recipient id", async () => {
  const response = await fetch(`${baseUrl}/message-requests`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${"a".repeat(43)}`,
      "content-type": "application/json"
    },
    body: JSON.stringify({ recipientUserId: "not-a-uuid" })
  });

  assert.equal(response.status, 400);
});

test("POST /auth/logout returns no content", async () => {
  const response = await fetch(`${baseUrl}/auth/logout`, {
    method: "POST",
    headers: { authorization: `Bearer ${"a".repeat(43)}` }
  });

  assert.equal(response.status, 204);
  assert.equal(await response.text(), "");
});
