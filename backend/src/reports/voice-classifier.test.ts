import assert from "node:assert/strict";
import { test } from "node:test";
import Anthropic from "@anthropic-ai/sdk";
import { RateLimitExceededError } from "../rate-limit.js";
import { classifyByKeywords, parseAiClassification, VOICE_MODEL, VoiceReportClassifier } from "./voice-classifier.js";

test("keywords recognise reports in several languages", () => {
  const cases: Array<[string, string, string]> = [
    ["Da vorne ist ein Unfall", "accident", "de"],
    ["There is a crash on the left lane", "accident", "en"],
    ["Sağ şeritte kaza var", "accident", "tr"],
    ["Nesreća kod izlaza", "accident", "hr"],
    ["Baustelle, rechte Spur gesperrt", "roadworks", "de"],
    ["Lavori in corso", "roadworks", "it"],
    ["Polizeikontrolle nach der Kurve", "police", "de"],
    ["Policja stoi przy zjeździe", "police", "pl"],
    ["Langer Stau", "jam", "de"],
    ["Kolona na avtocesti", "jam", "sl"],
    ["Glatteis auf der Brücke", "hazard", "de"],
    ["Pozor, nebezpečí na silnici", "hazard", "cs"]
  ];
  for (const [sentence, type, language] of cases) {
    const result = classifyByKeywords(sentence);
    assert.equal(result.type, type, sentence);
    assert.equal(result.language, language, sentence);
  }
});

test("a jam caused by something more specific gives the specific type", () => {
  assert.equal(classifyByKeywords("Stau wegen Unfall").type, "accident");
});

test("unclear or mixed sentences are not guessed", () => {
  assert.equal(classifyByKeywords("Hallo, wie geht es dir?").type, null);
  assert.equal(classifyByKeywords("Unfall und Polizei").type, null);
});

test("the AI answer is validated and cleaned", () => {
  const created = parseAiClassification(JSON.stringify({
    type: "accident", language: "de", summary: " Auffahrunfall,\u0000 zwei Autos ", location_hint: "Ausfahrt Graz-West", question: ""
  }));
  assert.deepEqual(created, {
    type: "accident", language: "de", summary: "Auffahrunfall, zwei Autos", locationHint: "Ausfahrt Graz-West",
    question: null, source: "ai"
  });
  const unclear = parseAiClassification(JSON.stringify({
    type: "unclear", language: "en", summary: "", location_hint: "", question: "What happened?"
  }));
  assert.equal(unclear.type, null);
  assert.equal(unclear.question, "What happened?");
  assert.equal(parseAiClassification("not json").type, null);
  assert.equal(parseAiClassification(JSON.stringify({ type: "ufo", language: "xx1" })).language, null);
});

function fakeClient(reply: () => Promise<unknown>, requests: unknown[] = []) {
  return { messages: { create: async (body: unknown) => { requests.push(body); return reply(); } } } as never;
}

test("the AI gets only the spoken sentences, with structured output and low effort", async () => {
  const requests: Array<Record<string, unknown>> = [];
  const classifier = new VoiceReportClassifier(fakeClient(async () => ({
    stop_reason: "end_turn",
    content: [{ type: "text", text: JSON.stringify({
      type: "jam", language: "de", summary: "Stau", location_hint: "Gegenrichtung", question: ""
    }) }]
  }), requests));

  const result = await classifier.classify("user-1", ["Was ist los?", "Stau in der Gegenrichtung"]);
  assert.equal(result.type, "jam");
  assert.equal(result.locationHint, "Gegenrichtung");
  const request = requests[0]!;
  assert.equal(request.model, VOICE_MODEL);
  assert.deepEqual((request.output_config as { effort: string }).effort, "low");
  assert.equal((request.output_config as { format: { type: string } }).format.type, "json_schema");
  assert.equal(JSON.stringify(request.messages).includes("user-1"), false);
});

test("API errors fall back to keywords", async () => {
  const classifier = new VoiceReportClassifier(fakeClient(async () => {
    throw new Anthropic.APIConnectionError({ message: "offline" });
  }));
  assert.equal((await classifier.classify("user-1", ["Unfall"])).source, "keywords");
});

test("without a key only keywords are used and classifications are rate limited", async () => {
  const classifier = new VoiceReportClassifier(null);
  assert.equal(classifier.usesAi, false);
  for (let index = 0; index < 10; index++) await classifier.classify("user-2", ["Stau"]);
  await assert.rejects(classifier.classify("user-2", ["Stau"]), RateLimitExceededError);
});
