import { randomInt } from "node:crypto";
import { type GameOutcome, InvalidMoveError, type Player, type RoundGameType } from "./logic.js";

/**
 * Round games: both players pick in secret, the server reveals a round once both picked.
 * Board layout: [pick of player 1][pick of player 2][revealed rounds as pairs ...].
 * "." means "not picked yet". Rock-paper-scissors uses "r", "p", "s"; the plate duel stores
 * the chosen answer index "0"-"3".
 */
const NO_PICK = ".";
const RPS_PICKS = ["r", "p", "s"] as const;
const RPS_WINS_NEEDED = 3;
/** Safety net so endless draws still end. */
const RPS_MAX_ROUNDS = 15;
export const PLATE_DUEL_ROUNDS = 6;
const PLATE_DUEL_OPTIONS = 4;

export interface QuizQuestion {
  code: string;
  options: string[];
  answer: number;
}

/** German licence plate districts used by the plate duel. */
export const PLATE_DISTRICTS: ReadonlyArray<readonly [code: string, name: string]> = [
  ["B", "Berlin"], ["HH", "Hamburg"], ["M", "München"], ["K", "Köln"], ["F", "Frankfurt am Main"],
  ["S", "Stuttgart"], ["D", "Düsseldorf"], ["DO", "Dortmund"], ["E", "Essen"], ["HB", "Bremen"],
  ["H", "Hannover"], ["L", "Leipzig"], ["DD", "Dresden"], ["N", "Nürnberg"], ["DU", "Duisburg"],
  ["BO", "Bochum"], ["W", "Wuppertal"], ["BI", "Bielefeld"], ["BN", "Bonn"], ["MS", "Münster"],
  ["KA", "Karlsruhe"], ["MA", "Mannheim"], ["A", "Augsburg"], ["WI", "Wiesbaden"], ["BS", "Braunschweig"],
  ["C", "Chemnitz"], ["KI", "Kiel"], ["AC", "Aachen"], ["HAL", "Halle (Saale)"], ["MD", "Magdeburg"],
  ["FR", "Freiburg im Breisgau"], ["HL", "Lübeck"], ["EF", "Erfurt"], ["MZ", "Mainz"], ["HRO", "Rostock"],
  ["KS", "Kassel"], ["SB", "Saarbrücken"], ["P", "Potsdam"], ["OL", "Oldenburg"], ["OS", "Osnabrück"],
  ["HD", "Heidelberg"], ["R", "Regensburg"], ["IN", "Ingolstadt"], ["WÜ", "Würzburg"], ["UL", "Ulm"],
  ["WOB", "Wolfsburg"], ["GÖ", "Göttingen"], ["TR", "Trier"], ["J", "Jena"], ["CB", "Cottbus"],
  ["SN", "Schwerin"], ["KO", "Koblenz"], ["ER", "Erlangen"], ["BT", "Bayreuth"], ["PA", "Passau"],
  ["FL", "Flensburg"], ["LG", "Lüneburg"], ["GE", "Gelsenkirchen"], ["MG", "Mönchengladbach"], ["LEV", "Leverkusen"]
];

export function createRoundBoard(): string {
  return NO_PICK + NO_PICK;
}

export function createQuiz(random: (maximum: number) => number = randomInt): QuizQuestion[] {
  const districts = pickDistinct(PLATE_DISTRICTS.length, PLATE_DUEL_ROUNDS, random);
  return districts.map((districtIndex) => {
    const wrong = pickDistinct(PLATE_DISTRICTS.length - 1, PLATE_DUEL_OPTIONS - 1, random)
      .map((index) => (index >= districtIndex ? index + 1 : index));
    const answer = random(PLATE_DUEL_OPTIONS);
    const options = wrong.map((index) => PLATE_DISTRICTS[index]![1]);
    options.splice(answer, 0, PLATE_DISTRICTS[districtIndex]![1]);
    return { code: PLATE_DISTRICTS[districtIndex]![0], options, answer };
  });
}

/** Number of revealed rounds. */
export function completedRounds(board: string): number {
  return Math.max(0, (board.length - 2) / 2);
}

/** Stores the pick of `player` and reveals the round once both have picked. */
export function applyPick(type: RoundGameType, board: string, player: Player, choice: number): string {
  if (!Number.isInteger(choice)) throw new InvalidMoveError("Choice must be an integer");
  const symbol = type === "rock_paper_scissors"
    ? RPS_PICKS[choice]
    : choice >= 0 && choice < PLATE_DUEL_OPTIONS ? String(choice) : undefined;
  if (symbol === undefined) throw new InvalidMoveError("Choice does not exist");
  const slot = player - 1;
  if (board[slot] !== NO_PICK) throw new InvalidMoveError("You already picked this round");

  const picks = slot === 0 ? symbol + board[1] : board[0] + symbol;
  const rounds = board.slice(2);
  if (picks.includes(NO_PICK)) return picks + rounds;
  return NO_PICK + NO_PICK + rounds + picks;
}

export function scoreRounds(type: RoundGameType, board: string, quiz: QuizQuestion[] | null): [number, number] {
  const scores: [number, number] = [0, 0];
  for (let round = 0; round < completedRounds(board); round++) {
    const first = board[2 + round * 2]!;
    const second = board[3 + round * 2]!;
    if (type === "rock_paper_scissors") {
      const winner = rpsWinner(first, second);
      if (winner === 1) scores[0]++;
      if (winner === 2) scores[1]++;
    } else {
      const answer = String(quiz?.[round]?.answer);
      if (first === answer) scores[0]++;
      if (second === answer) scores[1]++;
    }
  }
  return scores;
}

export function evaluateRounds(type: RoundGameType, board: string, quiz: QuizQuestion[] | null): GameOutcome {
  const [first, second] = scoreRounds(type, board, quiz);
  const rounds = completedRounds(board);
  const over = type === "rock_paper_scissors"
    ? first >= RPS_WINS_NEEDED || second >= RPS_WINS_NEEDED || rounds >= RPS_MAX_ROUNDS
    : rounds >= PLATE_DUEL_ROUNDS;
  if (!over) return { winner: null, draw: false };
  if (first === second) return { winner: null, draw: true };
  return { winner: first > second ? 1 : 2, draw: false };
}

/** Hides picks of the running round: "x" means "already picked". */
export function maskPendingPicks(board: string): string {
  return board.slice(0, 2).replace(/[^.]/g, "x") + board.slice(2);
}

function rpsWinner(first: string, second: string): Player | null {
  if (first === second) return null;
  const beats: Record<string, string> = { r: "s", p: "r", s: "p" };
  return beats[first] === second ? 1 : 2;
}

function pickDistinct(size: number, count: number, random: (maximum: number) => number): number[] {
  const pool = Array.from({ length: size }, (_, index) => index);
  for (let index = 0; index < count; index++) {
    const swap = index + random(size - index);
    [pool[index], pool[swap]] = [pool[swap]!, pool[index]!];
  }
  return pool.slice(0, count);
}
