import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import type { AddressInfo } from "node:net";
import { io as createClient, type Socket } from "socket.io-client";
import { createApp } from "../app.js";
import type { AuthOperations } from "../auth/types.js";
import { RealtimeEventBus } from "./events.js";
import { TrafficJamSocketServer } from "./socket-server.js";

const validToken = "a".repeat(43);
const recipientUserId = "22222222-2222-4222-8222-222222222222";
const auth = {
  async getProfile(token: string) {
    if (token !== validToken) throw new Error("invalid token");
    return {
      id: recipientUserId,
      email: "recipient@example.com",
      username: "Recipient",
      visibilityEnabled: true,
      nearbyRadiusMeters: 500 as const
    };
  }
} as AuthOperations;
const events = new RealtimeEventBus();
const httpServer = createApp({ auth });
const socketServer = new TrafficJamSocketServer(httpServer, auth, events);
let baseUrl = "";

before(async () => {
  await new Promise<void>((resolve) => httpServer.listen(0, "127.0.0.1", resolve));
  baseUrl = `http://127.0.0.1:${(httpServer.address() as AddressInfo).port}`;
});

after(async () => {
  socketServer.stop();
  await new Promise<void>((resolve, reject) => {
    httpServer.close((error) => error ? reject(error) : resolve());
  });
});

test("authenticated recipient receives a newly created message request", async () => {
  const client = createClient(baseUrl, {
    auth: { token: validToken },
    transports: ["websocket"],
    forceNew: true
  });
  try {
    await once(client, "session:ready");
    const received = once(client, "message-request:created");
    events.publishMessageRequestCreated({
      recipientUserId,
      request: {
        id: "11111111-1111-4111-8111-111111111111",
        senderUserId: "33333333-3333-4333-8333-333333333333",
        senderUsername: "Sender",
        status: "pending",
        createdAt: "2030-01-01T00:00:00.000Z"
      }
    });

    const request = await received as { senderUsername: string };
    assert.equal(request.senderUsername, "Sender");
  } finally {
    client.disconnect();
  }
});

test("connection without a valid access token is rejected", async () => {
  const client = createClient(baseUrl, {
    auth: { token: "invalid" },
    transports: ["websocket"],
    forceNew: true,
    reconnection: false
  });
  try {
    const error = await once(client, "connect_error") as Error;
    assert.equal(error.message, "unauthorized");
  } finally {
    client.disconnect();
  }
});

function once(socket: Socket, event: string): Promise<unknown> {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => reject(new Error(`Timed out waiting for ${event}`)), 2_000);
    socket.once(event, (value) => {
      clearTimeout(timeout);
      resolve(value);
    });
  });
}
