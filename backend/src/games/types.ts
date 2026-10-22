import type { GameType } from "./logic.js";

export type GameStatus = "invited" | "active" | "finished" | "declined" | "cancelled";

export interface Game {
  id: string;
  conversationId: string;
  type: GameType;
  status: GameStatus;
  inviterUserId: string;
  inviteeUserId: string;
  /** Row by row: "." empty, "1" inviter, "2" invitee. */
  board: string;
  currentTurnUserId: string | null;
  winnerUserId: string | null;
  result: "win" | "draw" | null;
  moveCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface GameOperations {
  getCurrentGame(accessToken: string, conversationId: string): Promise<Game | null>;
  inviteToGame(accessToken: string, conversationId: string, type: GameType): Promise<Game>;
  respondToGameInvite(accessToken: string, gameId: string, accept: boolean): Promise<Game>;
  makeMove(accessToken: string, gameId: string, move: number): Promise<Game>;
  endGame(accessToken: string, gameId: string): Promise<Game>;
}

/** The game exists but does not allow this action right now (wrong turn, already over, ...). */
export class GameStateError extends Error {}
