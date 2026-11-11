import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import { test } from "node:test";
import { NotJamMemberError } from "../jams/types.js";
import { LocationRequiredError } from "../reports/types.js";
import { channelRoom, createLiveToken, liveConfigFromEnv, LiveService, LiveUnavailableError } from "./service.js";

const config = { url: "wss://live.example.test", apiKey: "key", apiSecret: "secret-for-tests" };
const decode = (part: string) => JSON.parse(Buffer.from(part, "base64url").toString()) as Record<string, any>;

function user(mutedUntil: string | null = null) {
  return { getProfile: async () => ({ id: "u1", email: "a@x.test", displayName: "Fahrer-1", mutedUntil }) } as never;
}

function pool(member: boolean, position: { latitude: number; longitude: number } | null) {
  return {
    query: async (sql: string) => sql.includes("jam_group_members")
      ? { rowCount: member ? 1 : 0, rows: [] }
      : { rowCount: position ? 1 : 0, rows: position ? [position] : [] }
  } as never;
}

test("the token is a signed LiveKit JWT for one room, microphone only", () => {
  const token = createLiveToken(config, { identity: "u1", name: "Fahrer-1", room: "jam-g1", canSpeak: true, nowSeconds: 1000 });
  const [header, payload, signature] = token.split(".");
  assert.equal(signature, createHmac("sha256", config.apiSecret).update(`${header}.${payload}`).digest("base64url"));
  const claims = decode(payload!);
  assert.equal(claims.iss, "key");
  assert.equal(claims.sub, "u1");
  assert.equal(claims.exp, 1000 + 6 * 3600);
  assert.deepEqual(claims.video, {
    room: "jam-g1", roomJoin: true, canSubscribe: true, canPublish: true, canPublishSources: ["microphone"],
    canPublishData: false, canUpdateOwnMetadata: false
  });
});

test("jam group members get the group room; others not", async () => {
  const access = await new LiveService(pool(true, null), user(), config, () => 0).access("t", { groupId: "g1" });
  assert.equal(access.room, "jam-g1");
  assert.equal(access.canSpeak, true);
  assert.equal(access.url, config.url);
  await assert.rejects(new LiveService(pool(false, null), user(), config).access("t", { groupId: "g1" }), NotJamMemberError);
});

test("muted drivers may only listen", async () => {
  const access = await new LiveService(pool(true, null), user("2030-01-01T00:00:00Z"), config, () => 0).access("t", { groupId: "g1" });
  assert.equal(access.canSpeak, false);
  assert.equal(decode(access.token.split(".")[1]!).video.canPublish, false);
});

test("a channel is split into areas, like the radio range", async () => {
  const service = new LiveService(pool(true, { latitude: 47.06, longitude: 15.44 }), user(), config, () => 0);
  assert.equal((await service.access("t", { channel: "019" })).room, channelRoom("19", 47.06, 15.44));
  assert.notEqual(channelRoom("19", 47.06, 15.44), channelRoom("19", 48.2, 16.37));
  await assert.rejects(new LiveService(pool(true, null), user(), config).access("t", { channel: "19" }), LocationRequiredError);
});

test("without LiveKit settings live radio is not available", async () => {
  assert.equal(liveConfigFromEnv({}), null);
  await assert.rejects(new LiveService(pool(true, null), user(), null).access("t", { groupId: "g1" }), LiveUnavailableError);
});
