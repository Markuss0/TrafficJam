import assert from "node:assert/strict";
import { test } from "node:test";
import Anthropic from "@anthropic-ai/sdk";
import type { AuthenticatedUser, AuthOperations } from "../auth/types.js";
import { findBadWord, MessageFilter } from "./filter.js";
import { MessageBlockedError, ModerationService, MutedError } from "./service.js";

test("the word list finds insults in several languages and simple disguises", () => {
  for (const text of [
    "Du Arschloch!", "fuck off", "F u c k", "f*u*c*k you", "Hurensohn", "Ficken", "WIIICHSER",
    "orospu çocuğu", "jebem ti", "picka ti materina", "kurwa mać", "vaffanculo", "a$$hole", "baszd meg",
    "Espèce de connard", "hijo de puta", "vai tomar no caralho", "klootzak", "muie", "FDP"
  ]) {
    assert.ok(findBadWord(text), text);
  }
});

test("normal traffic talk is not blocked", () => {
  for (const text of [
    "Stau seit 20 Minuten, so ein Mist", "Wie lange noch?", "Danke für die Info!", "Kann jemand ein Pic schicken?",
    "Ausfahrt Graz-West ist gesperrt", "Amina sitzt im Auto hinter mir", "Geçit kapalı", "Herr Pedersen fährt vor",
    "Der Idiot vor mir blinkt nicht", "Musik-Tipps willkommen", "Remont na A2",
    "Curva peligrosa después del túnel", "Hoera, de file lost op!", "In the future please slow down", "Pedestres na estrada",
    "Bouchon sur l'A7", "Atasco en la A-6", "Disputa de tráfico"
  ]) {
    assert.equal(findBadWord(text), null, text);
  }
});

test("the AI check only runs when a key is set and fails open", async () => {
  assert.equal(new MessageFilter(null).usesAi, false);
  assert.equal((await new MessageFilter(null).check("Hallo")).blocked, false);

  const requests: Array<Record<string, unknown>> = [];
  const flagging = new MessageFilter({
    messages: {
      create: async (body: Record<string, unknown>) => {
        requests.push(body);
        return { stop_reason: "end_turn", content: [{ type: "text", text: JSON.stringify({ flagged: true, category: "threat" }) }] };
      }
    }
  } as never);
  assert.deepEqual(await flagging.check("Ich warte an der Ausfahrt auf dich"), { blocked: true, reason: "KI: threat" });
  assert.equal(requests[0]!.model, "claude-haiku-5-5");

  const offline = new MessageFilter({
    messages: { create: async () => { throw new Anthropic.APIConnectionError({ message: "offline" }); } }
  } as never);
  assert.equal((await offline.check("Hallo")).blocked, false);
});

function fakePool() {
  let strikes = 0;
  return {
    query: async (sql: string) => {
      if (sql.startsWith("INSERT INTO user_strikes")) strikes++;
      if (sql.includes("count(*)::int AS count")) return { rows: [{ count: strikes }] };
      if (sql.startsWith("UPDATE users SET muted_until")) return { rows: [{ muted_until: new Date(Date.now() + 3_600_000) }] };
      return { rows: [] };
    }
  };
}

test("a blocked message is not delivered and counts as a strike; muted users are stopped first", async () => {
  const users: Record<string, Partial<AuthenticatedUser>> = {
    t1: { id: "u1", email: "a@example.com", mutedUntil: null },
    t2: { id: "u2", email: "b@example.com", mutedUntil: new Date(Date.now() + 60_000).toISOString() }
  };
  const auth = { getProfile: async (token: string) => users[token] } as unknown as AuthOperations;
  const moderation = new ModerationService(fakePool() as never, auth, undefined, "", new MessageFilter(null));

  await moderation.checkMessage("t1", "Alles gut hier");
  await assert.rejects(moderation.checkMessage("t1", "du wichser"), (error) =>
    error instanceof MessageBlockedError && error.strike.step === "warning");
  await assert.rejects(moderation.checkMessage("t2", "Hallo"), MutedError);
});

test("a flagged radio transcript gives a strike and leaves only a short snippet for the admin", async () => {
  const queries: Array<{ sql: string; values: unknown[] }> = [];
  let strikes = 0;
  const pool = {
    query: async (sql: string, values: unknown[] = []) => {
      queries.push({ sql, values });
      if (sql.startsWith("INSERT INTO user_strikes")) strikes++;
      if (sql.includes("count(*)::int AS count")) return { rows: [{ count: strikes }] };
      return { rows: [] };
    }
  };
  const auth = { getProfile: async () => ({ id: "u1", email: "a@example.com", mutedUntil: null }) } as unknown as AuthOperations;
  const moderation = new ModerationService(pool as never, auth, undefined, "", new MessageFilter(null));

  assert.equal(await moderation.checkRadioTranscript("t", "Stau auf der A2, alle stehen"), null);
  assert.equal(queries.length, 0);

  const strike = await moderation.checkRadioTranscript("t", "du bist ein Arschloch");
  assert.equal(strike?.step, "warning");
  const report = queries.find((query) => query.sql.includes("INSERT INTO user_reports"))!;
  assert.equal(report.values[0], "u1");
  assert.match(report.values[1] as string, /Arschloch/);
});
