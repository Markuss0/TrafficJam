import Anthropic from "@anthropic-ai/sdk";

/**
 * Strong insults, slurs and sexual abuse in the languages of the region (de, en, tr, hr/bs/sr,
 * hu, it, sl, cs, pl, fr, es, pt, nl, ro). Lower case, without accents. "prefix" also matches longer words
 * ("arschloecher"), "exact" only the whole word (short words that appear inside harmless ones).
 * Kept to clear cases on purpose: mild words such as "Idiot" are allowed.
 */
const BAD_WORDS: Array<{ word: string; mode: "prefix" | "exact" }> = [
  // de
  ...["arschloch", "wichser", "hurensohn", "fotze", "schlampe", "missgeburt", "spast", "schwuchtel", "neger",
    "kanake", "fick", "drecksau", "nutte", "hure"].map((word) => ({ word, mode: "prefix" as const })),
  // en
  ...["fuck", "motherfuck", "cunt", "bitch", "asshole", "dickhead", "faggot", "nigger", "nigga", "retard", "whore",
    "slut"].map((word) => ({ word, mode: "prefix" as const })),
  // tr
  ...["orospu", "siktir", "yarrak", "gavat", "kahpe", "aminakoy"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "amk", mode: "exact" }, { word: "ibne", mode: "exact" },
  // hr / bs / sr / sl
  ...["jebem", "jebi", "picka", "picku", "kurac", "kurca", "kurva", "pizda"].map((word) => ({ word, mode: "prefix" as const })),
  // hu
  { word: "peder", mode: "exact" }, { word: "geci", mode: "exact" },
  ...["picsa", "baszd", "baszom", "kurvaany"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "fasz", mode: "exact" }, { word: "buzi", mode: "exact" },
  // it
  ...["cazzo", "vaffanculo", "stronzo", "puttana", "troia", "frocio", "coglion"].map((word) => ({ word, mode: "prefix" as const })),
  // cs
  ...["zmrd", "curak", "kurvy"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "pica", mode: "exact" },
  // pl
  ...["kurwa", "chuj", "pierdol", "jebac", "skurwysyn", "cipa"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "pedal", mode: "exact" },
  // fr
  ...["connard", "connasse", "salope", "encule", "batard", "pute"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "fdp", mode: "exact" }, { word: "ntm", mode: "exact" }, { word: "pede", mode: "exact" },
  // es
  ...["gilipollas", "cabron", "puta", "hijoputa", "maricon", "pendejo", "zorra"].map((word) => ({ word, mode: "prefix" as const })),
  // pt
  ...["caralho", "foda", "cabrao", "viado", "buceta", "arrombado"].map((word) => ({ word, mode: "prefix" as const })),
  // nl
  ...["klootzak", "kanker", "tering", "mongool"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "kut", mode: "exact" }, { word: "lul", mode: "exact" }, { word: "hoer", mode: "exact" },
  // ro (not "curva": also the Spanish/Portuguese word for a bend in the road; not "futu": "future")
  ...["futut", "bulangiu", "pizdo"].map((word) => ({ word, mode: "prefix" as const })),
  { word: "pula", mode: "exact" }, { word: "muie", mode: "exact" }
];

const LEET: Record<string, string> = { "0": "o", "1": "i", "3": "e", "4": "a", "5": "s", "7": "t", "@": "a", "$": "s" };

export function normalizeForFilter(text: string): string {
  return text
    .toLowerCase()
    .replace(/[013457@$]/g, (character) => LEET[character] ?? character)
    .normalize("NFD").replace(/\p{M}/gu, "")
    .replace(/ł/g, "l").replace(/đ/g, "d").replace(/ı/g, "i").replace(/ß/g, "ss")
    // "fiiiick" -> "fick"
    .replace(/(\p{L})\1{2,}/gu, "$1")
    .replace(/[^\p{L}\p{N}]+/gu, " ")
    .trim();
}

/** The matched bad word, or null. Also finds words written with gaps ("f u c k"). */
export function findBadWord(text: string): string | null {
  const normalized = normalizeForFilter(text);
  const words = normalized.split(" ");
  for (const { word, mode } of BAD_WORDS) {
    if (words.some((candidate) => (mode === "exact" ? candidate === word : candidate.startsWith(word)))) return word;
  }
  // Gaps between single letters: "f u c k" or "f.u.c.k".
  const joinedSingles = normalized.replace(/\b(\p{L}) (?=\p{L}\b)/gu, "$1");
  if (joinedSingles !== normalized) {
    for (const { word } of BAD_WORDS) {
      if (word.length >= 4 && joinedSingles.split(" ").some((candidate) => candidate.startsWith(word))) return word;
    }
  }
  return null;
}

const AI_MODEL = "claude-haiku-5-5";
const AI_PROMPT = `You check short chat messages between drivers in a traffic app for abuse.
Flag only clear insults, harassment, hate speech, threats, sexual harassment or spam, in any language.
Normal frustration about traffic, mild swearing about the situation and jokes are fine.`;
const AI_SCHEMA = {
  type: "object",
  properties: {
    flagged: { type: "boolean" },
    category: { type: "string", enum: ["none", "insult", "hate", "threat", "sexual", "spam"] }
  },
  required: ["flagged", "category"],
  additionalProperties: false
} as const;

export interface FilterResult {
  blocked: boolean;
  reason: string | null;
}

type MessagesClient = Pick<Anthropic, "messages">;

/**
 * Checks a chat text before it is delivered: first the word list, then (only with
 * ANTHROPIC_API_KEY) Claude Haiku. Only the message text goes to the AI. If the AI is not
 * reachable, the message passes (the word list already ran).
 */
export class MessageFilter {
  constructor(private readonly client: MessagesClient | null = createClientFromEnv()) {}

  get usesAi(): boolean {
    return this.client !== null;
  }

  async check(text: string): Promise<FilterResult> {
    const word = findBadWord(text);
    if (word) return { blocked: true, reason: `Wortliste: ${word}` };
    if (!this.client) return { blocked: false, reason: null };
    try {
      const response = await this.client.messages.create({
        model: AI_MODEL,
        max_tokens: 1024,
        system: AI_PROMPT,
        messages: [{ role: "user", content: text.slice(0, 1_000) }],
        output_config: { effort: "low", format: { type: "json_schema", schema: AI_SCHEMA } }
      });
      if (response.stop_reason === "refusal" || response.stop_reason === "max_tokens") return { blocked: false, reason: null };
      const block = response.content.find((entry) => entry.type === "text");
      if (!block || block.type !== "text") return { blocked: false, reason: null };
      const parsed = JSON.parse(block.text) as { flagged?: unknown; category?: unknown };
      return parsed.flagged === true
        ? { blocked: true, reason: `KI: ${typeof parsed.category === "string" ? parsed.category : "abuse"}` }
        : { blocked: false, reason: null };
    } catch (error) {
      if (error instanceof Anthropic.APIError || error instanceof SyntaxError) {
        console.error("Message filter AI check failed, word list only");
        return { blocked: false, reason: null };
      }
      throw error;
    }
  }
}

function createClientFromEnv(): MessagesClient | null {
  return process.env.ANTHROPIC_API_KEY?.trim() ? new Anthropic() : null;
}
