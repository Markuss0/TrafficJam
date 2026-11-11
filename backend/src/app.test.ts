import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import type { AddressInfo } from "node:net";
import {
  RegistrationConflictError,
  type AuthOperations,
  type RegisterInput
} from "./auth/types.js";
import {
  BlockedError,
  InvalidTargetError,
  RequestAlreadyHandledError,
  type ChatOperations
} from "./chat/types.js";
import { InvalidMoveError } from "./games/logic.js";
import { GameStateError, type Game, type GameOperations } from "./games/types.js";
import { type JamOperations, NotJamMemberError } from "./jams/types.js";
import { LocationRequiredError, type TrafficReport, type TrafficReportOperations } from "./reports/types.js";
import {
  CURRENT_PRIVACY_VERSION,
  OutdatedConsentVersionError,
  WrongPasswordError,
  type PrivacyOperations
} from "./privacy/types.js";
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
        nickname: null,
        displayName: input.username,
        visibilityEnabled: true,
        nearbyRadiusMeters: 500,
        chatRequestsEnabled: true, car: null, plateDistrict: null, statusText: null, mutedUntil: null, spokenLanguages: []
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
        nickname: null,
        displayName: "TestDriver",
        visibilityEnabled: true,
        nearbyRadiusMeters: 500,
        chatRequestsEnabled: true, car: null, plateDistrict: null, statusText: null, mutedUntil: null, spokenLanguages: []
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
      nickname: null,
      displayName: "TestDriver",
      visibilityEnabled: true,
      nearbyRadiusMeters: 500,
        chatRequestsEnabled: true, car: null, plateDistrict: null, statusText: null, mutedUntil: null, spokenLanguages: []
    };
  },
  async updateProfile(_token, input) {
    return {
      id: "user-1",
      email: "driver@example.com",
      username: input.username ?? "TestDriver",
      nickname: input.nickname ?? null,
      displayName: input.nickname ?? input.username ?? "TestDriver",
      visibilityEnabled: input.visibilityEnabled ?? true,
      nearbyRadiusMeters: input.nearbyRadiusMeters ?? 500,
      chatRequestsEnabled: input.chatRequestsEnabled ?? true,
      car: input.car ?? null,
      plateDistrict: input.plateDistrict ?? null,
      statusText: input.statusText ?? null,
      mutedUntil: null,
      spokenLanguages: input.spokenLanguages ?? [],
      vehicleType: input.vehicleType ?? "car"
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
      online: true,
      chatRequestsEnabled: true,
      car: "VW Golf",
      plateDistrict: "W",
      statusText: null,
      spokenLanguages: ["de", "en"],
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
const ownUserId = "44444444-4444-4444-8444-444444444444";
const otherUserId = "55555555-5555-4555-8555-555555555555";
const conversationId = "66666666-6666-4666-8666-666666666666";
const requestId = "77777777-7777-4777-8777-777777777777";
const sampleMessage = {
  id: "88888888-8888-4888-8888-888888888888",
  conversationId,
  senderUserId: ownUserId,
  body: "Hallo",
  kind: "text" as const,
  voiceDurationMs: null,
  createdAt: "2030-01-01T00:00:00.000Z"
};
const sampleConversation = {
  id: conversationId,
  otherUser: { id: otherUserId, username: "Other" },
  createdAt: "2030-01-01T00:00:00.000Z",
  lastMessage: null,
  unreadCount: 2
};
const chatCalls: Array<{ method: string; args: unknown[] }> = [];
const chat: ChatOperations = {
  async listMessageRequests() {
    return {
      incoming: [{
        id: requestId,
        otherUser: { id: otherUserId, username: "Other" },
        status: "pending",
        createdAt: "2030-01-01T00:00:00.000Z"
      }],
      outgoing: []
    };
  },
  async respondToMessageRequest(_token, id, accept) {
    chatCalls.push({ method: "respond", args: [id, accept] });
    if (id === "99999999-9999-4999-8999-999999999999") {
      throw new RequestAlreadyHandledError("handled");
    }
    return {
      request: {
        id,
        otherUser: { id: otherUserId, username: "Other" },
        status: accept ? "accepted" : "rejected",
        createdAt: "2030-01-01T00:00:00.000Z"
      },
      conversation: accept ? sampleConversation : null
    };
  },
  async listConversations() {
    return [sampleConversation];
  },
  async getMessages(_token, id, options) {
    chatCalls.push({ method: "getMessages", args: [id, options] });
    return { messages: [sampleMessage], nextBefore: null };
  },
  async sendMessage(_token, id, body) {
    chatCalls.push({ method: "sendMessage", args: [id, body] });
    if (body === "blocked") throw new BlockedError("blocked");
    return { ...sampleMessage, body };
  },
  async markConversationRead(_token, id) {
    chatCalls.push({ method: "markRead", args: [id] });
  },
  async sendVoiceMessage(_token, id, audio, durationMs) {
    chatCalls.push({ method: "voice", args: [id, audio.length, durationMs] });
    return { ...sampleMessage, kind: "voice", body: "🎤 Sprachnachricht", voiceDurationMs: durationMs };
  },
  async getVoice(_token, id) {
    return id === sampleMessage.id ? Buffer.from("audio") : null;
  },
  async blockUser(_token, userId) {
    chatCalls.push({ method: "blockUser", args: [userId] });
    if (userId === ownUserId) throw new InvalidTargetError("self");
  },
  async reportUser(_token, input) {
    chatCalls.push({ method: "reportUser", args: [input] });
    return { id: "12121212-1212-4212-8212-121212121212" };
  },
  async listBlockedUsers() {
    return [{ id: otherUserId, username: "Other" }];
  },
  async unblockUser(_token, userId) {
    chatCalls.push({ method: "unblockUser", args: [userId] });
  }
};
const gameId = "13131313-1313-4313-8313-131313131313";
const sampleGame: Game = {
  id: gameId,
  conversationId,
  type: "tic_tac_toe",
  status: "active",
  inviterUserId: ownUserId,
  inviteeUserId: otherUserId,
  board: ".........",
  scores: null,
  quiz: null,
  currentTurnUserId: ownUserId,
  winnerUserId: null,
  result: null,
  moveCount: 0,
  createdAt: "2030-01-01T00:00:00.000Z",
  updatedAt: "2030-01-01T00:00:00.000Z"
};
const gameCalls: Array<{ method: string; args: unknown[] }> = [];
const games: GameOperations = {
  async getCurrentGame() {
    return null;
  },
  async inviteToGame(_token, id, type) {
    gameCalls.push({ method: "invite", args: [id, type] });
    return { ...sampleGame, type, status: "invited", currentTurnUserId: null };
  },
  async respondToGameInvite(_token, id, accept) {
    gameCalls.push({ method: "respond", args: [id, accept] });
    return { ...sampleGame, status: accept ? "active" : "declined" };
  },
  async getOwnShips() {
    return [];
  },
  async getOwnWord() {
    return null;
  },
  async playWord() {
    return sampleGame;
  },
  async claimTimeout() {
    return sampleGame;
  },
  async makeMove(_token, id, move) {
    gameCalls.push({ method: "move", args: [id, move] });
    if (move === 4) throw new GameStateError("It is not your turn");
    if (move === 8) throw new InvalidMoveError("taken");
    return { ...sampleGame, board: "1........", moveCount: 1, currentTurnUserId: otherUserId };
  },
  async endGame(_token, id) {
    gameCalls.push({ method: "end", args: [id] });
    return { ...sampleGame, status: "cancelled", currentTurnUserId: null };
  }
};
const authHeaders = {
  authorization: `Bearer ${"a".repeat(43)}`,
  "content-type": "application/json"
};
const jamGroupId = "14141414-1414-4414-8414-141414141414";
const jamCalls: Array<{ method: string; args: unknown[] }> = [];
const sampleJam = {
  bearingDegrees: null,
  invited: false,
  clearing: false,
  id: jamGroupId, name: "Stau bei Oberwart", centerLatitude: 47.29, centerLongitude: 16.2,
  path: [[47.29, 16.199], [47.29, 16.201]] as Array<[number, number]>, memberCount: 4, lengthMeters: 800,
  averageSpeedKmh: 6, lanes: 2, road: "A2", placeName: "Oberwart", estimatedCars: 213, minutesToEnd: 8, trend: "steady" as const,
  startedAt: "2030-01-01T00:00:00.000Z", closesAt: null, distanceMeters: 300,
  membership: "member" as const, unreadCount: 2, members: [{ id: otherUserId, username: "Other" }]
};
const jams: JamOperations = {
  async listJamGroups() { return [sampleJam]; },
  async getJamGroup() { return sampleJam; },
  async joinJamGroup(_token, id) { jamCalls.push({ method: "join", args: [id] }); return sampleJam; },
  async leaveJamGroup(_token, id) {
    jamCalls.push({ method: "leave", args: [id] });
    if (id === "15151515-1515-4515-8515-151515151515") throw new NotJamMemberError("no");
  },
  async getJamMessages() { return { messages: [], nextBefore: null }; },
  async markJamGroupRead(_token, id) { jamCalls.push({ method: "read", args: [id] }); },
  async sendJamVoiceMessage(_token, id, _audio, durationMs) {
    return { id: "17171717-1717-4717-8717-171717171717", groupId: id, senderUserId: ownUserId, senderUsername: "TestDriver",
      body: "🎤 Sprachnachricht", kind: "voice", voiceDurationMs: durationMs, createdAt: "2030-01-01T00:00:00.000Z",
      senderDistanceMeters: null };
  },
  async getJamVoice() { return null; },
  async declineJamInvite() {},
  async reportClearing() { return sampleJam; },
  async placeBet() { return { open: true, ownMinutes: 10, bets: [] }; },
  async listBets() { return { open: true, ownMinutes: null, bets: [] }; },
  async getSlfRound() { return null; },
  async startSlfRound() { return null; },
  async answerSlfRound() { return null; },
  async sendJamMessage(_token, id, body) {
    jamCalls.push({ method: "send", args: [id, body] });
    return { id: "16161616-1616-4616-8616-161616161616", groupId: id, senderUserId: ownUserId,
      senderUsername: "TestDriver", body, kind: "text", voiceDurationMs: null, createdAt: "2030-01-01T00:00:00.000Z",
      senderDistanceMeters: null };
  }
};
const trafficReportId = "19191919-1919-4919-8919-191919191919";
const reportCalls: Array<{ method: string; args: unknown[] }> = [];
const sampleReport: TrafficReport = {
  id: trafficReportId, type: "accident", latitude: 47.29, longitude: 16.2, bearingDegrees: 90, text: null,
  hasPhoto: false, reporterUsername: "TestDriver", mine: true, createdAt: "2030-01-01T00:00:00.000Z",
  expiresAt: "2030-01-01T01:00:00.000Z", distanceMeters: 0, sameDirection: true, confirmations: 0, goneVotes: 0,
  myVote: null
};
let reportLocationMissing = false;
const reports: TrafficReportOperations = {
  async createReport(_token, input) {
    reportCalls.push({ method: "create", args: [input] });
    if (reportLocationMissing) throw new LocationRequiredError("no location");
    return { ...sampleReport, type: input.type, text: input.text };
  },
  async createVoiceReport(_token, input) {
    reportCalls.push({ method: "voice", args: [input] });
    if (input.turns.at(-1) === "hmm") return { status: "unclear", question: "Was ist passiert?", language: "de" };
    return { status: "created", report: { ...sampleReport, type: "accident" }, language: "de", source: "keywords" };
  },
  async attachPhoto(_token, id, jpeg) {
    reportCalls.push({ method: "photo", args: [id, jpeg.length] });
    return { ...sampleReport, hasPhoto: true };
  },
  async listReports() { return [sampleReport]; },
  async getPhoto(_token, id) { return id === trafficReportId ? Buffer.from("jpeg") : null; },
  async vote(_token, id, vote) {
    reportCalls.push({ method: "vote", args: [id, vote] });
    return vote === "gone" ? null : { ...sampleReport, confirmations: 1 };
  },
  async getDriverStats() { return { points: 0, confirmedReports: 0, badges: [] }; },
  async deleteReport(_token, id) { reportCalls.push({ method: "delete", args: [id] }); },
  async reportAbuse(_token, id, input) {
    reportCalls.push({ method: "abuse", args: [id, input] });
    return { id: "20202020-2020-4020-8020-202020202020" };
  }
};
const privacyCalls: { method: string; args: unknown[] }[] = [];
const privacy: PrivacyOperations = {
  async getConsent() {
    return { version: null, consentedAt: null, currentVersion: CURRENT_PRIVACY_VERSION };
  },
  async recordConsent(_token, version) {
    privacyCalls.push({ method: "consent", args: [version] });
    if (version !== CURRENT_PRIVACY_VERSION) throw new OutdatedConsentVersionError("Outdated privacy version");
    return { version, consentedAt: "2030-01-01T00:00:00.000Z", currentVersion: CURRENT_PRIVACY_VERSION };
  },
  async exportData() {
    return { account: { username: "TestDriver" } };
  },
  async deleteAccount(_token, password) {
    privacyCalls.push({ method: "delete", args: [password] });
    if (password !== "correct-password") throw new WrongPasswordError("Wrong password");
  }
};
const server = createApp({ auth, chat, games, jams, reports, privacy });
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
      password: "a secure password",
      ageConfirmed: true
    })
  });

  assert.equal(response.status, 201);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(receivedRegistration, {
    email: "driver@example.com",
    username: "TestDriver",
    password: "a secure password",
    ageConfirmed: true
  });
  const body = await response.json() as { accessToken: string };
  assert.equal(body.accessToken, "test-token");
});

test("POST /auth/register only takes car, truck or motorcycle", async () => {
  // Invalid input is rejected before the registration rate limit counts it.
  const response = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ email: "trucker@example.com", username: "Trucker", password: "secure12", ageConfirmed: true, vehicleType: "bus" })
  });
  assert.equal(response.status, 400);
});

test("POST /auth/register requires the age confirmation (16+)", async () => {
  for (const ageConfirmed of [undefined, false, "true"]) {
    const response = await fetch(`${baseUrl}/auth/register`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ email: "young@example.com", username: "YoungDriver", password: "secure12", ageConfirmed })
    });
    assert.equal(response.status, 400);
  }
});

test("POST /auth/register rejects short passwords", async () => {
  const response = await fetch(`${baseUrl}/auth/register`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      email: "driver@example.com",
      username: "TestDriver",
      password: "short7!",
      ageConfirmed: true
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
          password: "secure12",
          ageConfirmed: true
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
        password: "secure12",
        ageConfirmed: true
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
      password: "secure12",
      ageConfirmed: true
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

test("PATCH /me accepts car, plate district, status, wide radius and the chat request switch", async () => {
  const response = await fetch(`${baseUrl}/me`, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${"a".repeat(43)}`,
      "content-type": "application/json"
    },
    body: JSON.stringify({
      car: "  VW Golf ",
      plateDistrict: "hh",
      statusText: "",
      nearbyRadiusMeters: 25_000,
      chatRequestsEnabled: false
    })
  });

  assert.equal(response.status, 200);
  const body = await response.json() as {
    user: { car: string; plateDistrict: string; statusText: string | null; nearbyRadiusMeters: number;
      chatRequestsEnabled: boolean };
  };
  assert.equal(body.user.car, "VW Golf");
  assert.equal(body.user.plateDistrict, "HH");
  assert.equal(body.user.statusText, null);
  assert.equal(body.user.nearbyRadiusMeters, 25_000);
  assert.equal(body.user.chatRequestsEnabled, false);
});

test("PATCH /me rejects invalid plate districts and radius values", async () => {
  for (const payload of [{ plateDistrict: "M1" }, { nearbyRadiusMeters: 60_000 }, { car: "x".repeat(41) }]) {
    const response = await fetch(`${baseUrl}/me`, {
      method: "PATCH",
      headers: {
        authorization: `Bearer ${"a".repeat(43)}`,
        "content-type": "application/json"
      },
      body: JSON.stringify(payload)
    });
    assert.equal(response.status, 400);
  }
});

test("PATCH /me cleans the nickname, empty clears it and all car fields may stay empty", async () => {
  const patch = (payload: object) => fetch(`${baseUrl}/me`, {
    method: "PATCH",
    headers: { authorization: `Bearer ${"a".repeat(43)}`, "content-type": "application/json" },
    body: JSON.stringify(payload)
  });

  const set = await patch({ nickname: "  Stau\u0000   Lena ​ " });
  assert.equal(set.status, 200);
  const setBody = await set.json() as { user: { nickname: string | null; displayName: string } };
  assert.equal(setBody.user.nickname, "Stau Lena");
  assert.equal(setBody.user.displayName, "Stau Lena");

  const cleared = await patch({ nickname: "   ", car: "", plateDistrict: "", statusText: null });
  assert.equal(cleared.status, 200);
  const clearedBody = await cleared.json() as {
    user: { nickname: string | null; displayName: string; car: string | null; plateDistrict: string | null };
  };
  assert.equal(clearedBody.user.nickname, null);
  assert.equal(clearedBody.user.displayName, "TestDriver");
  assert.equal(clearedBody.user.car, null);
  assert.equal(clearedBody.user.plateDistrict, null);

  for (const nickname of ["L", "x".repeat(21), 42]) assert.equal((await patch({ nickname })).status, 400);
});

test("PATCH /me sets the vehicle type", async () => {
  const patch = (vehicleType: unknown) => fetch(`${baseUrl}/me`, {
    method: "PATCH",
    headers: { authorization: `Bearer ${"a".repeat(43)}`, "content-type": "application/json" },
    body: JSON.stringify({ vehicleType })
  });
  const ok = await patch("motorcycle");
  assert.equal(ok.status, 200);
  assert.equal((await ok.json() as { user: { vehicleType: string } }).user.vehicleType, "motorcycle");
  for (const wrong of ["bus", "", 1, null]) assert.equal((await patch(wrong)).status, 400);
});

test("PATCH /me stores up to six spoken languages as lower-case codes", async () => {
  const patch = (payload: object) => fetch(`${baseUrl}/me`, {
    method: "PATCH",
    headers: { authorization: `Bearer ${"a".repeat(43)}`, "content-type": "application/json" },
    body: JSON.stringify(payload)
  });
  const ok = await patch({ spokenLanguages: ["DE", "en", "hr", "de"] });
  assert.equal(ok.status, 200);
  assert.deepEqual((await ok.json() as { user: { spokenLanguages: string[] } }).user.spokenLanguages, ["de", "en", "hr"]);
  for (const spokenLanguages of [["deu"], ["a1"], ["de", "en", "hr", "it", "hu", "sl", "cs"], "de"]) {
    assert.equal((await patch({ spokenLanguages })).status, 400);
  }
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

test("GET /message-requests lists incoming and outgoing requests", async () => {
  const response = await fetch(`${baseUrl}/message-requests`, { headers: authHeaders });

  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  const body = await response.json() as { incoming: Array<{ id: string }>; outgoing: unknown[] };
  assert.equal(body.incoming[0]?.id, requestId);
  assert.deepEqual(body.outgoing, []);
});

test("GET /message-requests requires a bearer token", async () => {
  const response = await fetch(`${baseUrl}/message-requests`);

  assert.equal(response.status, 401);
});

test("POST /message-requests/:id/accept returns the new conversation", async () => {
  const response = await fetch(`${baseUrl}/message-requests/${requestId}/accept`, {
    method: "POST",
    headers: authHeaders
  });

  assert.equal(response.status, 200);
  const body = await response.json() as { request: { status: string }; conversation: { id: string } };
  assert.equal(body.request.status, "accepted");
  assert.equal(body.conversation.id, conversationId);
  assert.deepEqual(chatCalls.at(-1), { method: "respond", args: [requestId, true] });
});

test("POST /message-requests/:id/reject rejects without a conversation", async () => {
  const response = await fetch(`${baseUrl}/message-requests/${requestId}/reject`, {
    method: "POST",
    headers: authHeaders
  });

  assert.equal(response.status, 200);
  const body = await response.json() as { request: { status: string }; conversation: null };
  assert.equal(body.request.status, "rejected");
  assert.equal(body.conversation, null);
  assert.deepEqual(chatCalls.at(-1), { method: "respond", args: [requestId, false] });
});

test("POST /message-requests/:id/accept rejects an invalid id", async () => {
  const response = await fetch(`${baseUrl}/message-requests/not-a-uuid/accept`, {
    method: "POST",
    headers: authHeaders
  });

  assert.equal(response.status, 400);
});

test("answering an already answered request returns 409", async () => {
  const response = await fetch(
    `${baseUrl}/message-requests/99999999-9999-4999-8999-999999999999/accept`,
    { method: "POST", headers: authHeaders }
  );

  assert.equal(response.status, 409);
});

test("GET /conversations lists conversations", async () => {
  const response = await fetch(`${baseUrl}/conversations`, { headers: authHeaders });

  assert.equal(response.status, 200);
  const body = await response.json() as { conversations: Array<{ id: string }> };
  assert.equal(body.conversations[0]?.id, conversationId);
});

test("GET /conversations/:id/messages forwards pagination parameters", async () => {
  const before = sampleMessage.id;
  const response = await fetch(
    `${baseUrl}/conversations/${conversationId}/messages?before=${before}&limit=10`,
    { headers: authHeaders }
  );

  assert.equal(response.status, 200);
  const body = await response.json() as { messages: unknown[]; nextBefore: null };
  assert.equal(body.messages.length, 1);
  assert.deepEqual(chatCalls.at(-1), {
    method: "getMessages",
    args: [conversationId, { before, limit: 10 }]
  });
});

test("GET /conversations/:id/messages uses a default page size", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/messages`, {
    headers: authHeaders
  });

  assert.equal(response.status, 200);
  assert.deepEqual(chatCalls.at(-1), { method: "getMessages", args: [conversationId, { limit: 30 }] });
});

for (const limit of ["0", "101", "abc"]) {
  test(`GET /conversations/:id/messages rejects limit=${limit}`, async () => {
    const response = await fetch(
      `${baseUrl}/conversations/${conversationId}/messages?limit=${limit}`,
      { headers: authHeaders }
    );

    assert.equal(response.status, 400);
  });
}

test("POST /conversations/:id/messages trims and sends a message", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/messages`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ body: "  Stau ab Ausfahrt 12  " })
  });

  assert.equal(response.status, 201);
  const body = await response.json() as { message: { body: string } };
  assert.equal(body.message.body, "Stau ab Ausfahrt 12");
  assert.deepEqual(chatCalls.at(-1), {
    method: "sendMessage",
    args: [conversationId, "Stau ab Ausfahrt 12"]
  });
});

for (const [label, text] of [["empty", "   "], ["too long", "x".repeat(1001)]] as const) {
  test(`POST /conversations/:id/messages rejects a ${label} message`, async () => {
    const response = await fetch(`${baseUrl}/conversations/${conversationId}/messages`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ body: text })
    });

    assert.equal(response.status, 400);
  });
}

test("POST /conversations/:id/messages returns 403 for blocked conversations", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/messages`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ body: "blocked" })
  });

  assert.equal(response.status, 403);
});

test("POST /blocks blocks a user", async () => {
  const response = await fetch(`${baseUrl}/blocks`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ userId: otherUserId })
  });

  assert.equal(response.status, 204);
  assert.deepEqual(chatCalls.at(-1), { method: "blockUser", args: [otherUserId] });
});

test("POST /blocks rejects blocking yourself", async () => {
  const response = await fetch(`${baseUrl}/blocks`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ userId: ownUserId })
  });

  assert.equal(response.status, 400);
});

test("POST /reports stores a report with optional fields", async () => {
  const response = await fetch(`${baseUrl}/reports`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ userId: otherUserId, reason: "spam", details: "  Werbung  ", conversationId })
  });

  assert.equal(response.status, 201);
  assert.deepEqual(chatCalls.at(-1), {
    method: "reportUser",
    args: [{ userId: otherUserId, reason: "spam", details: "Werbung", conversationId }]
  });
});

test("POST /reports rejects an unknown reason", async () => {
  const response = await fetch(`${baseUrl}/reports`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ userId: otherUserId, reason: "boring" })
  });

  assert.equal(response.status, 400);
});

test("GET /blocks lists blocked users", async () => {
  const response = await fetch(`${baseUrl}/blocks`, { headers: authHeaders });

  assert.equal(response.status, 200);
  const body = await response.json() as { users: Array<{ username: string }> };
  assert.equal(body.users[0]?.username, "Other");
});

test("DELETE /blocks/:userId unblocks a user", async () => {
  const response = await fetch(`${baseUrl}/blocks/${otherUserId}`, {
    method: "DELETE",
    headers: authHeaders
  });

  assert.equal(response.status, 204);
  assert.deepEqual(chatCalls.at(-1), { method: "unblockUser", args: [otherUserId] });
});

test("DELETE /blocks/:userId rejects an invalid id", async () => {
  const response = await fetch(`${baseUrl}/blocks/nope`, { method: "DELETE", headers: authHeaders });

  assert.equal(response.status, 400);
});

test("GET /conversations/:id/game returns null without a game", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/game`, { headers: authHeaders });

  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { game: null });
});

test("POST /conversations/:id/games invites to a game", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/games`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ type: "connect_four" })
  });

  assert.equal(response.status, 201);
  const body = await response.json() as { game: { status: string; type: string } };
  assert.equal(body.game.status, "invited");
  assert.deepEqual(gameCalls.at(-1), { method: "invite", args: [conversationId, "connect_four"] });
});

for (const type of ["rock_paper_scissors", "plate_duel"]) {
  test(`POST /conversations/:id/games accepts ${type}`, async () => {
    const response = await fetch(`${baseUrl}/conversations/${conversationId}/games`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ type })
    });

    assert.equal(response.status, 201);
    assert.deepEqual(gameCalls.at(-1), { method: "invite", args: [conversationId, type] });
  });
}

test("POST /conversations/:id/read marks the conversation as read", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/read`, {
    method: "POST",
    headers: authHeaders
  });

  assert.equal(response.status, 204);
  assert.deepEqual(chatCalls.at(-1), { method: "markRead", args: [conversationId] });
});

test("POST /conversations/:id/games rejects unknown games", async () => {
  const response = await fetch(`${baseUrl}/conversations/${conversationId}/games`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ type: "chess" })
  });

  assert.equal(response.status, 400);
});

for (const [action, accept] of [["accept", true], ["decline", false]] as const) {
  test(`POST /games/:id/${action} answers the invitation`, async () => {
    const response = await fetch(`${baseUrl}/games/${gameId}/${action}`, {
      method: "POST",
      headers: authHeaders
    });

    assert.equal(response.status, 200);
    assert.deepEqual(gameCalls.at(-1), { method: "respond", args: [gameId, accept] });
  });
}

test("POST /games/:id/moves forwards a valid move", async () => {
  const response = await fetch(`${baseUrl}/games/${gameId}/moves`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ move: 0 })
  });

  assert.equal(response.status, 200);
  const body = await response.json() as { game: { board: string } };
  assert.equal(body.game.board, "1........");
  assert.deepEqual(gameCalls.at(-1), { method: "move", args: [gameId, 0] });
});

for (const move of [-1, 0x110000, 1.5, "3"]) {
  test(`POST /games/:id/moves rejects move=${JSON.stringify(move)}`, async () => {
    const response = await fetch(`${baseUrl}/games/${gameId}/moves`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ move })
    });

    assert.equal(response.status, 400);
  });
}

test("moves out of turn return 409 and illegal moves return 400", async () => {
  const outOfTurn = await fetch(`${baseUrl}/games/${gameId}/moves`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ move: 4 })
  });
  assert.equal(outOfTurn.status, 409);

  const illegal = await fetch(`${baseUrl}/games/${gameId}/moves`, {
    method: "POST",
    headers: authHeaders,
    body: JSON.stringify({ move: 8 })
  });
  assert.equal(illegal.status, 400);
});

test("POST /games/:id/end ends the game", async () => {
  const response = await fetch(`${baseUrl}/games/${gameId}/end`, { method: "POST", headers: authHeaders });

  assert.equal(response.status, 200);
  assert.deepEqual(gameCalls.at(-1), { method: "end", args: [gameId] });
});

test("GET /jam-groups lists nearby jam groups", async () => {
  const response = await fetch(`${baseUrl}/jam-groups`, { headers: authHeaders });
  assert.equal(response.status, 200);
  const body = await response.json() as { groups: Array<{ id: string; memberCount: number }> };
  assert.equal(body.groups[0]!.id, jamGroupId);
});

test("POST /jam-groups/:id/join, messages and leave reach the jam service", async () => {
  assert.equal((await fetch(`${baseUrl}/jam-groups/${jamGroupId}/join`, { method: "POST", headers: authHeaders })).status, 200);
  const sent = await fetch(`${baseUrl}/jam-groups/${jamGroupId}/messages`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ body: "Hallo Stau" })
  });
  assert.equal(sent.status, 201);
  assert.deepEqual(jamCalls.at(-1), { method: "send", args: [jamGroupId, "Hallo Stau"] });
  assert.equal((await fetch(`${baseUrl}/jam-groups/${jamGroupId}/leave`, { method: "POST", headers: authHeaders })).status, 204);
  const notMember = await fetch(`${baseUrl}/jam-groups/15151515-1515-4515-8515-151515151515/leave`, {
    method: "POST", headers: authHeaders
  });
  assert.equal(notMember.status, 403);
});

test("POST /conversations/:id/voice stores a voice message and GET /voice/:id returns the audio", async () => {
  const upload = await fetch(`${baseUrl}/conversations/${conversationId}/voice`, {
    method: "POST",
    headers: { authorization: authHeaders.authorization, "content-type": "audio/mp4", "x-duration-ms": "7000" },
    body: Buffer.alloc(2_000, 1)
  });
  assert.equal(upload.status, 201);
  assert.deepEqual(chatCalls.at(-1), { method: "voice", args: [conversationId, 2_000, 7_000] });
  const audio = await fetch(`${baseUrl}/voice/${sampleMessage.id}`, { headers: authHeaders });
  assert.equal(audio.status, 200);
  assert.equal(audio.headers.get("content-type"), "audio/mp4");
  const missing = await fetch(`${baseUrl}/voice/18181818-1818-4818-8818-181818181818`, { headers: authHeaders });
  assert.equal(missing.status, 404);
});

test("voice uploads reject wrong types, missing durations and long recordings", async () => {
  const cases: Array<[Record<string, string>, number]> = [
    [{ "content-type": "text/plain", "x-duration-ms": "5000" }, 415],
    [{ "content-type": "audio/mp4" }, 400],
    [{ "content-type": "audio/mp4", "x-duration-ms": "61000" }, 400]
  ];
  for (const [headers, status] of cases) {
    const response = await fetch(`${baseUrl}/jam-groups/${jamGroupId}/voice`, {
      method: "POST",
      headers: { authorization: authHeaders.authorization, ...headers },
      body: Buffer.alloc(2_000, 1)
    });
    assert.equal(response.status, status);
  }
});

test("POST /traffic-reports validates the type and text", async () => {
  const created = await fetch(`${baseUrl}/traffic-reports`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ type: "roadworks", text: "  Rechte Spur zu  " })
  });
  assert.equal(created.status, 201);
  assert.deepEqual(reportCalls.at(-1), { method: "create", args: [{ type: "roadworks", text: "Rechte Spur zu" }] });

  for (const body of [{ type: "ufo" }, { type: "police", text: "x".repeat(141) }]) {
    const response = await fetch(`${baseUrl}/traffic-reports`, {
      method: "POST", headers: authHeaders, body: JSON.stringify(body)
    });
    assert.equal(response.status, 400);
  }
});

test("POST /traffic-reports forwards a chosen map position and rejects half or invalid ones", async () => {
  const placed = await fetch(`${baseUrl}/traffic-reports`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ type: "hazard", latitude: 47.3, longitude: 16.21 })
  });
  assert.equal(placed.status, 201);
  assert.deepEqual(reportCalls.at(-1), {
    method: "create", args: [{ type: "hazard", text: null, position: { latitude: 47.3, longitude: 16.21 } }]
  });

  for (const body of [{ latitude: 47.3 }, { latitude: "47", longitude: 16 }, { latitude: 91, longitude: 16 }]) {
    const response = await fetch(`${baseUrl}/traffic-reports`, {
      method: "POST", headers: authHeaders, body: JSON.stringify({ type: "hazard", ...body })
    });
    assert.equal(response.status, 400);
  }
});

test("POST /traffic-reports/voice creates a report or returns the follow-up question", async () => {
  const created = await fetch(`${baseUrl}/traffic-reports/voice`, {
    method: "POST", headers: authHeaders,
    body: JSON.stringify({ turns: ["Unfall auf der rechten Spur"], latitude: 47.3, longitude: 16.2 })
  });
  assert.equal(created.status, 201);
  assert.equal((await created.json() as { status: string }).status, "created");
  assert.deepEqual(reportCalls.at(-1), {
    method: "voice", args: [{ turns: ["Unfall auf der rechten Spur"], position: { latitude: 47.3, longitude: 16.2 } }]
  });

  const unclear = await fetch(`${baseUrl}/traffic-reports/voice`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ transcript: "hmm" })
  });
  assert.equal(unclear.status, 200);
  assert.deepEqual(await unclear.json(), { status: "unclear", question: "Was ist passiert?", language: "de" });

  for (const body of [{ turns: [] }, { turns: ["a", "b", "c", "d"] }, { turns: ["  "] }, { transcript: 5 }]) {
    const response = await fetch(`${baseUrl}/traffic-reports/voice`, {
      method: "POST", headers: authHeaders, body: JSON.stringify(body)
    });
    assert.equal(response.status, 400);
  }
});

test("POST /traffic-reports needs a current location", async () => {
  reportLocationMissing = true;
  try {
    const response = await fetch(`${baseUrl}/traffic-reports`, {
      method: "POST", headers: authHeaders, body: JSON.stringify({ type: "jam" })
    });
    assert.equal(response.status, 409);
    assert.equal((await response.json() as { code: string }).code, "location_required");
  } finally {
    reportLocationMissing = false;
  }
});

test("GET /traffic-reports lists reports and their photo", async () => {
  const list = await fetch(`${baseUrl}/traffic-reports`, { headers: authHeaders });
  assert.equal(list.status, 200);
  assert.equal((await list.json() as { reports: TrafficReport[] }).reports[0]!.id, trafficReportId);

  const photo = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}/photo`, { headers: authHeaders });
  assert.equal(photo.status, 200);
  assert.equal(photo.headers.get("content-type"), "image/jpeg");
  const missing = await fetch(`${baseUrl}/traffic-reports/21212121-2121-4121-8121-212121212121/photo`, { headers: authHeaders });
  assert.equal(missing.status, 404);
});

test("PUT /traffic-reports/:id/photo accepts only JPEG", async () => {
  const wrongType = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}/photo`, {
    method: "PUT", headers: { authorization: authHeaders.authorization, "content-type": "image/png" }, body: Buffer.alloc(100)
  });
  assert.equal(wrongType.status, 415);
  const ok = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}/photo`, {
    method: "PUT", headers: { authorization: authHeaders.authorization, "content-type": "image/jpeg" }, body: Buffer.alloc(100)
  });
  assert.equal(ok.status, 200);
  assert.deepEqual(reportCalls.at(-1), { method: "photo", args: [trafficReportId, 100] });
});

test("traffic report votes, deletion and abuse reports reach the service", async () => {
  const vote = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}/votes`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ vote: "gone" })
  });
  assert.equal(vote.status, 200);
  assert.deepEqual(await vote.json(), { report: null });
  const badVote = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}/votes`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ vote: "maybe" })
  });
  assert.equal(badVote.status, 400);

  const abuse = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}/report`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ reason: "spam" })
  });
  assert.equal(abuse.status, 201);
  assert.deepEqual(reportCalls.at(-1), { method: "abuse", args: [trafficReportId, { reason: "spam" }] });

  const deleted = await fetch(`${baseUrl}/traffic-reports/${trafficReportId}`, { method: "DELETE", headers: authHeaders });
  assert.equal(deleted.status, 204);
  assert.deepEqual(reportCalls.at(-1), { method: "delete", args: [trafficReportId] });
});

test("privacy consent can be read and recorded with the current version only", async () => {
  const read = await fetch(`${baseUrl}/me/privacy`, { headers: authHeaders });
  assert.equal(read.status, 200);
  assert.deepEqual(await read.json(), {
    consent: { version: null, consentedAt: null, currentVersion: CURRENT_PRIVACY_VERSION }
  });

  const accepted = await fetch(`${baseUrl}/me/privacy`, {
    method: "PUT", headers: authHeaders, body: JSON.stringify({ version: CURRENT_PRIVACY_VERSION })
  });
  assert.equal(accepted.status, 200);
  assert.equal((await accepted.json()).consent.version, CURRENT_PRIVACY_VERSION);

  const outdated = await fetch(`${baseUrl}/me/privacy`, {
    method: "PUT", headers: authHeaders, body: JSON.stringify({ version: CURRENT_PRIVACY_VERSION + 1 })
  });
  assert.equal(outdated.status, 409);
  const invalid = await fetch(`${baseUrl}/me/privacy`, {
    method: "PUT", headers: authHeaders, body: JSON.stringify({ version: "1" })
  });
  assert.equal(invalid.status, 400);
  const anonymous = await fetch(`${baseUrl}/me/privacy`);
  assert.equal(anonymous.status, 401);
});

test("GET /me/data-export returns the data as a JSON download", async () => {
  const response = await fetch(`${baseUrl}/me/data-export`, { headers: authHeaders });
  assert.equal(response.status, 200);
  assert.match(response.headers.get("content-disposition") ?? "", /attachment/);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), { account: { username: "TestDriver" } });
});

test("POST /me/delete-account needs the right password", async () => {
  const missing = await fetch(`${baseUrl}/me/delete-account`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({})
  });
  assert.equal(missing.status, 400);

  const wrong = await fetch(`${baseUrl}/me/delete-account`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ password: "guess" })
  });
  assert.equal(wrong.status, 403);
  assert.equal((await wrong.json()).code, "wrong_password");

  const deleted = await fetch(`${baseUrl}/me/delete-account`, {
    method: "POST", headers: authHeaders, body: JSON.stringify({ password: "correct-password" })
  });
  assert.equal(deleted.status, 204);
  assert.deepEqual(privacyCalls.at(-1), { method: "delete", args: ["correct-password"] });
});
