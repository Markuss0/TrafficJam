import type { GameType } from "./logic.js";

export type GameStatus = "invited" | "active" | "finished" | "declined" | "cancelled";

export interface Game {
  id: string;
  conversationId: string;
  type: GameType;
  status: GameStatus;
  inviterUserId: string;
  inviteeUserId: string;
  /**
   * Turn games: row by row, "." empty, "1" inviter, "2" invitee.
   * Round games: two pick slots ("." open, "x" picked but hidden) followed by the revealed rounds.
   */
  board: string;
  /** Round games only: points so far. */
  scores: { inviter: number; invitee: number } | null;
  /**
   * Plate duel (country, code) or Stau-Quiz (kind, prompt). `answer` stays null until both players
   * answered that question.
   */
  quiz: Array<{
    country?: string;
    code?: string;
    kind?: "brand" | "capital" | "sign";
    prompt?: string;
    options: string[];
    answer: number | null;
  }> | null;
  /** Galgenmännchen: uncovered word; `word` stays null until the game is finished. */
  hangman?: { masked: string; maxWrong: number; word: string | null } | null;
  currentTurnUserId: string | null;
  winnerUserId: string | null;
  result: "win" | "draw" | null;
  moveCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface GameOperations {
  getCurrentGame(accessToken: string, conversationId: string): Promise<Game | null>;
  /** `word` is only used by Galgenmännchen. */
  inviteToGame(accessToken: string, conversationId: string, type: GameType, word?: unknown): Promise<Game>;
  respondToGameInvite(accessToken: string, gameId: string, accept: boolean): Promise<Game>;
  makeMove(accessToken: string, gameId: string, move: number): Promise<Game>;
  endGame(accessToken: string, gameId: string): Promise<Game>;
  /** Battleship: cells of the asking player's own ships. */
  getOwnShips(accessToken: string, gameId: string): Promise<number[]>;
  /** Galgenmännchen: the word, only for the player who chose it. */
  getOwnWord(accessToken: string, gameId: string): Promise<string | null>;
}

/** The game exists but does not allow this action right now (wrong turn, already over, ...). */
export class GameStateError extends Error {}
