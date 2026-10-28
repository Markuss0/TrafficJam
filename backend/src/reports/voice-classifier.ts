import Anthropic from "@anthropic-ai/sdk";
import { RateLimitExceededError } from "../rate-limit.js";
import { TRAFFIC_REPORT_TYPES, type TrafficReportType } from "./types.js";

export const VOICE_MODEL = "claude-haiku-5-5";
/** Spoken reports longer than this are cut before classification and storage. */
export const MAX_TRANSCRIPT_LENGTH = 140;

export interface VoiceClassification {
  /** null when the sentence is unclear: the app then asks "Was möchtest du melden?". */
  type: TrafficReportType | null;
  /** ISO 639-1 code of the spoken language when known, e.g. "de", "en", "tr". */
  language: string | null;
  /** Short description in the spoken language (AI only). */
  summary: string | null;
  /** Place as the driver said it, e.g. "Ausfahrt Graz-West, rechte Spur" (AI only). */
  locationHint: string | null;
  /** Follow-up question in the spoken language when unclear (AI only); the app reads it out. */
  question: string | null;
  source: "ai" | "keywords";
}

/**
 * Basic words per report type (lower case, without accents).
 * Languages: de, en, tr, bs/hr/sr, hu, it, sl, cs, pl.
 */
const KEYWORDS: Record<TrafficReportType, Array<{ word: string; language: string }>> = {
  accident: [
    ["unfall", "de"], ["crash", "en"], ["accident", "en"], ["collision", "en"], ["kaza", "tr"],
    ["nesreca", "hr"], ["sudar", "hr"], ["baleset", "hu"], ["incidente", "it"], ["nesreca", "sl"],
    ["nehoda", "cs"], ["wypadek", "pl"], ["kolizja", "pl"]
  ].map(([word, language]) => ({ word: word!, language: language! })),
  roadworks: [
    ["baustelle", "de"], ["bauarbeiten", "de"], ["roadworks", "en"], ["road works", "en"], ["construction", "en"],
    ["yol calismasi", "tr"], ["calisma", "tr"], ["radovi", "hr"], ["gradiliste", "hr"], ["utepites", "hu"],
    ["utfelujitas", "hu"], ["lavori", "it"], ["cantiere", "it"], ["dela na cesti", "sl"], ["gradbisce", "sl"],
    ["prace na silnici", "cs"], ["roboty drogowe", "pl"], ["remont", "pl"]
  ].map(([word, language]) => ({ word: word!, language: language! })),
  police: [
    ["polizei", "de"], ["kontrolle", "de"], ["blitzer", "de"], ["police", "en"], ["speed camera", "en"],
    ["polis", "tr"], ["radar", "tr"], ["policija", "hr"], ["rendor", "hu"], ["traffipax", "hu"],
    ["polizia", "it"], ["carabinieri", "it"], ["autovelox", "it"], ["policie", "cs"], ["policja", "pl"],
    ["fotoradar", "pl"]
  ].map(([word, language]) => ({ word: word!, language: language! })),
  jam: [
    ["stau", "de"], ["stockender verkehr", "de"], ["traffic jam", "en"], ["congestion", "en"], ["jam", "en"],
    ["trafik", "tr"], ["sikisiklik", "tr"], ["guzva", "hr"], ["zastoj", "hr"], ["dugo ", "hu"],
    ["torlodas", "hu"], ["coda", "it"], ["traffico", "it"], ["zastoj", "sl"], ["kolona", "sl"],
    ["zacpa", "cs"], ["kolona", "cs"], ["korek", "pl"], ["zator", "pl"]
  ].map(([word, language]) => ({ word: word!, language: language! })),
  hazard: [
    ["gefahr", "de"], ["glatteis", "de"], ["nebel", "de"], ["gegenstand", "de"], ["tier", "de"], ["geisterfahrer", "de"],
    ["hazard", "en"], ["danger", "en"], ["ice", "en"], ["fog", "en"], ["debris", "en"], ["wrong way", "en"],
    ["tehlike", "tr"], ["buzlanma", "tr"], ["opasnost", "hr"], ["poledica", "hr"], ["magla", "hr"],
    ["veszely", "hu"], ["pericolo", "it"], ["ghiaccio", "it"], ["nebbia", "it"],
    ["nevarnost", "sl"], ["megla", "sl"], ["nebezpeci", "cs"], ["naledi", "cs"], ["mlha", "cs"],
    ["niebezpieczenstwo", "pl"], ["golooledz", "pl"], ["mgla", "pl"]
  ].map(([word, language]) => ({ word: word!, language: language! })),
  other: []
};

function normalize(text: string): string {
  return text.toLowerCase().normalize("NFD").replace(/\p{M}/gu, "").replace(/ł/g, "l").replace(/đ/g, "d")
    .replace(/ı/g, "i").replace(/[^\p{L}\p{N} ]+/gu, " ").replace(/\s+/g, " ").trim();
}

/**
 * Multilingual keyword fallback. One matching type wins; "jam" plus one other type (e.g. "Stau wegen Unfall")
 * gives the other, more specific type. Anything else is unclear: the app asks again instead of guessing.
 */
export function classifyByKeywords(transcript: string): VoiceClassification {
  const words = ` ${normalize(transcript)} `;
  const matches = new Map<TrafficReportType, string>();
  for (const type of TRAFFIC_REPORT_TYPES) {
    for (const { word, language } of KEYWORDS[type]) {
      // Word-start match so "Staus" or "Unfallstelle" count, but "jam" does not match inside other words.
      if (words.includes(` ${word}`)) {
        if (!matches.has(type)) matches.set(type, language);
        break;
      }
    }
  }
  if (matches.size === 2 && matches.has("jam")) matches.delete("jam");
  const [match] = [...matches];
  if (matches.size !== 1 || !match) return unclear("keywords");
  return { type: match[0], language: match[1], summary: null, locationHint: null, question: null, source: "keywords" };
}

function unclear(source: VoiceClassification["source"], question: string | null = null): VoiceClassification {
  return { type: null, language: null, summary: null, locationHint: null, question, source };
}

const SYSTEM_PROMPT = `Drivers speak short traffic reports into a phone, in any language and in free sentences.
Sort the report into one category and extract what helps other drivers.
Categories:
- accident: crash or collision
- roadworks: construction site, lane closed for works
- police: police, traffic control, speed camera
- jam: traffic jam, slow or stopped traffic
- hazard: danger on the road (ice, fog, object or animal on the road, wrong-way driver, broken-down car)
- other: a traffic report that fits none of the above
- unclear: not a traffic report, or you cannot tell what is meant
Fields:
- language: ISO 639-1 code of the language spoken.
- summary: at most 80 characters in the language spoken, what happened (no names or phone numbers).
- location_hint: where, as the driver said it (exit, direction, lane, kilometre), in the language spoken; empty if not said.
- question: only for unclear, one short question in the language spoken that the driver can answer by voice; otherwise empty.
Earlier turns of the same report may come first; use them together with the last answer.`;

const OUTPUT_SCHEMA = {
  type: "object",
  properties: {
    type: { type: "string", enum: [...TRAFFIC_REPORT_TYPES, "unclear"] },
    language: { type: "string" },
    summary: { type: "string" },
    location_hint: { type: "string" },
    question: { type: "string" }
  },
  required: ["type", "language", "summary", "location_hint", "question"],
  additionalProperties: false
} as const;

function cleanField(value: unknown, maximumLength: number): string | null {
  if (typeof value !== "string") return null;
  const text = value.replace(/[\p{Cc}\p{Cf}]/gu, "").replace(/\s+/g, " ").trim().slice(0, maximumLength);
  return text || null;
}

/** Validates the model's JSON; anything unexpected counts as unclear. */
export function parseAiClassification(raw: string): VoiceClassification {
  let value: unknown;
  try {
    value = JSON.parse(raw);
  } catch {
    return unclear("ai");
  }
  const object = (value ?? {}) as Record<string, unknown>;
  const language = typeof object.language === "string" && /^[a-z]{2}$/.test(object.language) ? object.language : null;
  const type = TRAFFIC_REPORT_TYPES.find((entry) => entry === object.type) ?? null;
  if (!type) return { ...unclear("ai", cleanField(object.question, 120)), language };
  return {
    type,
    language,
    summary: cleanField(object.summary, 80),
    locationHint: cleanField(object.location_hint, 60),
    question: null,
    source: "ai"
  };
}

type MessagesClient = Pick<Anthropic, "messages">;

/** Per-user limit for voice classifications (they may call the AI). */
const VOICE_LIMIT = 10;
const VOICE_WINDOW_MS = 10 * 60 * 1_000;
/** The app asks again at most this often for one report. */
export const MAX_FOLLOW_UP_TURNS = 2;

export class VoiceReportClassifier {
  private readonly attempts = new Map<string, number[]>();

  /** Without a client (no ANTHROPIC_API_KEY) only the keyword fallback is used. */
  constructor(private readonly client: MessagesClient | null = createClientFromEnv()) {}

  get usesAi(): boolean {
    return this.client !== null;
  }

  /** `turns` are the driver's answers of one report, oldest first; the last one is the newest. */
  async classify(userId: string, turns: string[]): Promise<VoiceClassification> {
    this.checkLimit(userId);
    const texts = turns.slice(-(MAX_FOLLOW_UP_TURNS + 1)).map((turn) => turn.slice(0, MAX_TRANSCRIPT_LENGTH));
    const joined = texts.join(" ");
    if (!this.client) return classifyByKeywords(joined);
    try {
      // Only the spoken sentences go to the AI: no position, name or user id.
      const response = await this.client.messages.create({
        model: VOICE_MODEL,
        max_tokens: 1024,
        system: SYSTEM_PROMPT,
        messages: [{ role: "user", content: texts.map((text, index) => `Turn ${index + 1}: ${text}`).join("\n") }],
        output_config: { effort: "low", format: { type: "json_schema", schema: OUTPUT_SCHEMA } }
      });
      if (response.stop_reason === "refusal" || response.stop_reason === "max_tokens") return classifyByKeywords(joined);
      const block = response.content.find((entry) => entry.type === "text");
      return block && block.type === "text" ? parseAiClassification(block.text) : classifyByKeywords(joined);
    } catch (error) {
      if (error instanceof Anthropic.APIError) {
        console.error(`Voice classification failed (${error.status ?? "network"}), using keywords`);
        return classifyByKeywords(joined);
      }
      throw error;
    }
  }

  private checkLimit(userId: string): void {
    const now = Date.now();
    const recent = (this.attempts.get(userId) ?? []).filter((time) => now - time < VOICE_WINDOW_MS);
    if (recent.length >= VOICE_LIMIT) {
      throw new RateLimitExceededError(Math.ceil((VOICE_WINDOW_MS - (now - recent[0]!)) / 1_000));
    }
    recent.push(now);
    this.attempts.set(userId, recent);
  }
}

function createClientFromEnv(): MessagesClient | null {
  return process.env.ANTHROPIC_API_KEY?.trim() ? new Anthropic() : null;
}
