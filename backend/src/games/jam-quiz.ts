import { randomInt } from "node:crypto";

/**
 * "Stau-Quiz": 8 questions about car brands, capitals and traffic signs. Everything that is shown is
 * language-neutral (brand names, flags, capitals in their own language, sign symbols); the app adds
 * the question text and the meaning of sign keys in its own language.
 */
export const JAM_QUIZ_ROUNDS = 8;
const OPTIONS = 4;

export type JamQuizKind = "brand" | "capital" | "sign";

export interface JamQuizQuestion {
  kind: JamQuizKind;
  /** Brand name, flag (capital questions) or sign symbol. */
  prompt: string;
  /** Flags (brand), capital names (capital) or sign keys (sign). */
  options: string[];
  answer: number;
}

const BRANDS: Array<[string, string]> = [
  ["Volkswagen", "🇩🇪"], ["BMW", "🇩🇪"], ["Mercedes-Benz", "🇩🇪"], ["Audi", "🇩🇪"], ["Opel", "🇩🇪"], ["Porsche", "🇩🇪"],
  ["Škoda", "🇨🇿"], ["Tatra", "🇨🇿"], ["Fiat", "🇮🇹"], ["Ferrari", "🇮🇹"], ["Lamborghini", "🇮🇹"], ["Alfa Romeo", "🇮🇹"],
  ["Renault", "🇫🇷"], ["Peugeot", "🇫🇷"], ["Citroën", "🇫🇷"], ["Seat", "🇪🇸"], ["Cupra", "🇪🇸"], ["Volvo", "🇸🇪"],
  ["Saab", "🇸🇪"], ["Dacia", "🇷🇴"], ["Toyota", "🇯🇵"], ["Honda", "🇯🇵"], ["Mazda", "🇯🇵"], ["Nissan", "🇯🇵"],
  ["Suzuki", "🇯🇵"], ["Hyundai", "🇰🇷"], ["Kia", "🇰🇷"], ["Ford", "🇺🇸"], ["Tesla", "🇺🇸"], ["Jeep", "🇺🇸"],
  ["Mini", "🇬🇧"], ["Jaguar", "🇬🇧"], ["Land Rover", "🇬🇧"], ["Aston Martin", "🇬🇧"], ["Lada", "🇷🇺"], ["Togg", "🇹🇷"],
  ["BYD", "🇨🇳"], ["KTM", "🇦🇹"], ["Zastava", "🇷🇸"]
];

/** Capitals in their own language (Latin script). */
const CAPITALS: Array<[string, string]> = [
  ["🇦🇹", "Wien"], ["🇩🇪", "Berlin"], ["🇨🇭", "Bern"], ["🇮🇹", "Roma"], ["🇫🇷", "Paris"], ["🇪🇸", "Madrid"],
  ["🇵🇹", "Lisboa"], ["🇳🇱", "Amsterdam"], ["🇧🇪", "Bruxelles"], ["🇵🇱", "Warszawa"], ["🇨🇿", "Praha"],
  ["🇸🇰", "Bratislava"], ["🇭🇺", "Budapest"], ["🇸🇮", "Ljubljana"], ["🇭🇷", "Zagreb"], ["🇷🇴", "București"],
  ["🇧🇬", "Sofia"], ["🇷🇸", "Beograd"], ["🇧🇦", "Sarajevo"], ["🇬🇷", "Athína"], ["🇹🇷", "Ankara"],
  ["🇩🇰", "København"], ["🇸🇪", "Stockholm"], ["🇳🇴", "Oslo"], ["🇫🇮", "Helsinki"], ["🇮🇪", "Dublin"],
  ["🇬🇧", "London"], ["🇱🇺", "Luxembourg"], ["🇱🇮", "Vaduz"], ["🇲🇪", "Podgorica"], ["🇦🇱", "Tirana"], ["🇲🇰", "Skopje"]
];

/** Sign symbol and the key the app translates. */
export const SIGNS: Array<[string, string]> = [
  ["🛑", "stop"], ["⛔", "no_entry"], ["🚸", "children"], ["🚧", "roadworks"], ["🅿️", "parking"],
  ["🚳", "no_bicycles"], ["🚷", "no_pedestrians"], ["🚦", "traffic_lights"], ["⚠️", "danger"], ["🚏", "bus_stop"]
];

export function createJamQuiz(random: (maximum: number) => number = randomInt): JamQuizQuestion[] {
  const kinds: JamQuizKind[] = ["brand", "brand", "brand", "capital", "capital", "capital", "sign", "sign"];
  const order = shuffle(kinds, random);
  const used = new Set<string>();
  return order.map((kind) => {
    if (kind === "brand") {
      const [brand, flag] = pickUnused(BRANDS, used, random, (entry) => entry[0]);
      const flags = [...new Set(BRANDS.map((entry) => entry[1]))];
      return question(kind, brand, flag, flags, random);
    }
    if (kind === "capital") {
      const [flag, capital] = pickUnused(CAPITALS, used, random, (entry) => entry[0]);
      return question(kind, flag, capital, CAPITALS.map((entry) => entry[1]), random);
    }
    const [symbol, key] = pickUnused(SIGNS, used, random, (entry) => entry[0]);
    return question(kind, symbol, key, SIGNS.map((entry) => entry[1]), random);
  });
}

function question(kind: JamQuizKind, prompt: string, correct: string, pool: string[], random: (maximum: number) => number): JamQuizQuestion {
  const wrong = shuffle(pool.filter((option) => option !== correct), random).slice(0, OPTIONS - 1);
  const answer = random(OPTIONS);
  const options = [...wrong];
  options.splice(answer, 0, correct);
  return { kind, prompt, options, answer };
}

function pickUnused<T>(entries: T[], used: Set<string>, random: (maximum: number) => number, key: (entry: T) => string): T {
  const free = entries.filter((entry) => !used.has(key(entry)));
  const entry = free[random(free.length)]!;
  used.add(key(entry));
  return entry;
}

function shuffle<T>(items: T[], random: (maximum: number) => number): T[] {
  const copy = [...items];
  for (let index = copy.length - 1; index > 0; index--) {
    const swap = random(index + 1);
    [copy[index], copy[swap]] = [copy[swap]!, copy[index]!];
  }
  return copy;
}
