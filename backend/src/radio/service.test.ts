import assert from "node:assert/strict";
import { test } from "node:test";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { NotJamMemberError } from "../jams/types.js";
import { RateLimitExceededError } from "../rate-limit.js";
import { RealtimeEventBus, type RadioTransmissionEvent } from "../realtime/events.js";
import { InvalidChannelError, normalizeChannel, RadioService } from "./service.js";

test("channels are numbers 1-9999 or cleaned names", () => {
  assert.equal(normalizeChannel(19), "19");
  assert.equal(normalizeChannel(" 007 "), "7");
  assert.equal(normalizeChannel("  Trucker   Graz\u0000 "), "trucker graz");
  for (const bad of [0, 10_000, "x", "a".repeat(31), "Fuck you", null]) {
    assert.throws(() => normalizeChannel(bad), InvalidChannelError);
  }
});

function authFor(tokens: Record<string, string>): AuthOperations {
  return {
    getProfile: async (token: string) =>
      ({ id: tokens[token], displayName: `Name-${tokens[token]}` }) as AuthenticatedUser
  } as unknown as AuthOperations;
}

/** Fake database: everybody in `nearby` is within range, `members` belong to the jam group. */
function fakePool(nearby: string[], members: string[] = [], distances: Record<string, number> = {}) {
  const queries: string[] = [];
  return {
    queries,
    query: async (sql: string, values: unknown[]) => {
      queries.push(sql);
      // PostgreSQL rejects a query with a value that has no placeholder.
      values.forEach((_, index) => assert.ok(sql.includes(`$${index + 1}`), `no placeholder for value ${index + 1}`));
      if (sql.includes("current_driver_locations")) {
        return {
          rows: (values[1] as string[]).filter((id) => nearby.includes(id))
            .map((user_id) => ({ user_id, distance_meters: distances[user_id] ?? 1_000 }))
        };
      }
      if (sql.includes("jam_group_members")) return { rows: members.map((user_id) => ({ user_id })) };
      return { rows: (values[1] as string[]).map((user_id) => ({ user_id })) };
    }
  };
}

const audio = Buffer.alloc(500, 1);

test("a transmission reaches tuned-in drivers in range and is not stored", async () => {
  const events = new RealtimeEventBus();
  const received: RadioTransmissionEvent[] = [];
  events.onRadioTransmission((event) => received.push(event));
  const pool = fakePool(["b", "c"]);
  const radio = new RadioService(pool as never, authFor({ ta: "a", tb: "b", tc: "c", td: "d" }), events);

  await radio.setChannel("tb", "12");
  await radio.setChannel("tc", "7");
  await radio.setChannel("td", "12");
  assert.deepEqual(await radio.getStatus("tb"), { channel: "12", listeners: 0, rangeKm: 30 });

  const result = await radio.transmit("ta", { channel: "12" }, audio, 3_000);
  // b listens on 12 and is near; c is on another channel; d is on 12 but out of range.
  assert.equal(result.listeners, 1);
  assert.deepEqual(received[0]!.recipientUserIds, ["b"]);
  assert.equal(received[0]!.transmission.senderName, "Name-a");
  assert.equal(received[0]!.transmission.channel, "12");
  assert.equal(pool.queries.some((sql) => /INSERT|UPDATE|DELETE/.test(sql)), false);
  // Talking tunes the sender in.
  assert.equal((await radio.getStatus("ta")).channel, "12");
});

test("switching the radio off stops receiving", async () => {
  const events = new RealtimeEventBus();
  const received: RadioTransmissionEvent[] = [];
  events.onRadioTransmission((event) => received.push(event));
  const radio = new RadioService(fakePool(["b"]) as never, authFor({ ta: "a", tb: "b" }), events);
  await radio.setChannel("tb", "3");
  await radio.setChannel("tb", null);
  assert.equal((await radio.transmit("ta", { channel: "3" }, audio, 2_000)).listeners, 0);
  assert.equal(received.length, 0);
});

test("group radio reaches the other members and needs membership", async () => {
  const events = new RealtimeEventBus();
  const received: RadioTransmissionEvent[] = [];
  events.onRadioTransmission((event) => received.push(event));
  const radio = new RadioService(fakePool([], ["a", "b", "c"]) as never, authFor({ ta: "a", tx: "x" }), events);

  assert.equal((await radio.transmit("ta", { groupId: "g1" }, audio, 2_000)).listeners, 2);
  assert.deepEqual(received[0]!.recipientUserIds, ["b", "c"]);
  assert.equal(received[0]!.transmission.groupId, "g1");
  await assert.rejects(radio.transmit("tx", { groupId: "g1" }, audio, 2_000), NotJamMemberError);
});

test("a message arrives only within both users' ranges", async () => {
  const radio = new RadioService(
    fakePool(["b", "c"], [], { b: 20_000, c: 40_000 }) as never,
    authFor({ ta: "a", tb: "b", tc: "c" })
  );
  await radio.setChannel("tb", "5", 25);
  await radio.setChannel("tc", "5", 50);
  // a keeps 30 km: b (20 km, range 25) hears it, c (40 km) is outside a's range.
  assert.equal((await radio.transmit("ta", { channel: "5" }, audio, 1_000)).listeners, 1);
  await radio.setChannel("ta", "5", 10);
  assert.equal((await radio.getStatus("ta")).listeners, 0);
});

test("active channels nearby are listed with their listeners", async () => {
  const radio = new RadioService(fakePool(["b", "c"]) as never, authFor({ ta: "a", tb: "b", tc: "c", td: "d" }));
  await radio.setChannel("tb", "19");
  await radio.setChannel("tc", "19");
  await radio.setChannel("td", "trucker");
  await radio.setChannel("ta", "9");
  assert.deepEqual(await radio.listActiveChannels("ta"), [
    { channel: "19", listeners: 2 },
    { channel: "9", listeners: 0 }
  ]);
});

test("transmissions are rate limited per user", async () => {
  const radio = new RadioService(fakePool([]) as never, authFor({ ta: "a" }));
  for (let index = 0; index < 5; index++) await radio.transmit("ta", { channel: "1" }, audio, 1_000);
  await assert.rejects(radio.transmit("ta", { channel: "1" }, audio, 1_000), RateLimitExceededError);
});
