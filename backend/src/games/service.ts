import { DatabaseError, type Pool, type PoolClient } from "pg";
import type { AuthOperations } from "../auth/types.js";
import { requireConversationPartner } from "../chat/service.js";
import { NotFoundError } from "../chat/types.js";
import type { RealtimeEventBus } from "../realtime/events.js";
import { applyMove, createBoard, evaluateBoard, type GameType, type Player } from "./logic.js";
import { type Game, type GameOperations, type GameStatus, GameStateError } from "./types.js";

interface GameRow {
  id: string;
  conversation_id: string;
  game_type: GameType;
  status: GameStatus;
  inviter_user_id: string;
  invitee_user_id: string;
  board: string;
  current_turn_user_id: string | null;
  winner_user_id: string | null;
  move_count: number;
  created_at: Date;
  updated_at: Date;
}

const GAME_COLUMNS = `id, conversation_id, game_type, status, inviter_user_id, invitee_user_id, board,
  current_turn_user_id, winner_user_id, move_count, created_at, updated_at`;

export class GameService implements GameOperations {
  constructor(
    private readonly pool: Pool,
    private readonly auth: AuthOperations,
    private readonly realtimeEvents?: RealtimeEventBus
  ) {}

  async getCurrentGame(accessToken: string, conversationId: string): Promise<Game | null> {
    const user = await this.auth.getProfile(accessToken);
    await requireConversationPartner(this.pool, user.id, conversationId);
    const result = await this.pool.query<GameRow>(
      `SELECT ${GAME_COLUMNS} FROM games
       WHERE conversation_id = $1
       ORDER BY created_at DESC
       LIMIT 1`,
      [conversationId]
    );
    return result.rows[0] ? toGame(result.rows[0]) : null;
  }

  async inviteToGame(accessToken: string, conversationId: string, type: GameType): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    const inviteeUserId = await requireConversationPartner(this.pool, user.id, conversationId);
    try {
      const result = await this.pool.query<GameRow>(
        `INSERT INTO games (conversation_id, game_type, inviter_user_id, invitee_user_id, board)
         VALUES ($1, $2, $3, $4, $5)
         RETURNING ${GAME_COLUMNS}`,
        [conversationId, type, user.id, inviteeUserId, createBoard(type)]
      );
      const game = toGame(result.rows[0]!);
      this.realtimeEvents?.publishGameUpdated({ game, actorUsername: user.username, invited: true });
      return game;
    } catch (error) {
      if (error instanceof DatabaseError && error.code === "23505") {
        throw new GameStateError("A game is already open in this conversation");
      }
      throw error;
    }
  }

  async respondToGameInvite(accessToken: string, gameId: string, accept: boolean): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.username, (row) => {
      if (row.status !== "invited") throw new GameStateError("Game is not waiting for an answer");
      if (row.invitee_user_id !== user.id) throw new GameStateError("Only the invited player can answer");
      return accept
        ? { status: "active", current_turn_user_id: row.inviter_user_id }
        : { status: "declined", current_turn_user_id: null };
    });
  }

  async makeMove(accessToken: string, gameId: string, move: number): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.username, (row) => {
      if (row.status !== "active") throw new GameStateError("Game is not active");
      if (row.current_turn_user_id !== user.id) throw new GameStateError("It is not your turn");
      const player: Player = row.inviter_user_id === user.id ? 1 : 2;
      const board = applyMove(row.game_type, row.board, player, move);
      const outcome = evaluateBoard(row.game_type, board);
      const finished = outcome.winner !== null || outcome.draw;
      return {
        board,
        move_count: row.move_count + 1,
        status: finished ? "finished" : "active",
        winner_user_id: outcome.winner === null
          ? null
          : outcome.winner === 1 ? row.inviter_user_id : row.invitee_user_id,
        current_turn_user_id: finished
          ? null
          : player === 1 ? row.invitee_user_id : row.inviter_user_id
      };
    });
  }

  async endGame(accessToken: string, gameId: string): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.username, (row) => {
      if (row.status !== "invited" && row.status !== "active") {
        throw new GameStateError("Game is already over");
      }
      return { status: "cancelled", current_turn_user_id: null };
    }, { skipBlockCheck: true });
  }

  /**
   * Loads the game with a row lock, lets `change` validate and compute the new values, stores
   * them and publishes the result. Serializes concurrent moves on the same game.
   */
  private async updateLocked(
    gameId: string,
    userId: string,
    username: string,
    change: (row: GameRow) => Partial<GameRow>,
    options: { skipBlockCheck?: boolean } = {}
  ): Promise<Game> {
    const client = await this.pool.connect();
    let game: Game;
    try {
      await client.query("BEGIN");
      const row = await lockGame(client, gameId, userId);
      if (!options.skipBlockCheck) await requireConversationPartner(client, userId, row.conversation_id);
      const updates = change(row);
      const next = { ...row, ...updates };
      const result = await client.query<GameRow>(
        `UPDATE games
         SET status = $2, board = $3, current_turn_user_id = $4, winner_user_id = $5,
             move_count = $6, updated_at = now()
         WHERE id = $1
         RETURNING ${GAME_COLUMNS}`,
        [gameId, next.status, next.board, next.current_turn_user_id, next.winner_user_id, next.move_count]
      );
      await client.query("COMMIT");
      game = toGame(result.rows[0]!);
    } catch (error) {
      await client.query("ROLLBACK");
      throw error;
    } finally {
      client.release();
    }
    this.realtimeEvents?.publishGameUpdated({ game, actorUsername: username, invited: false });
    return game;
  }
}

async function lockGame(client: PoolClient, gameId: string, userId: string): Promise<GameRow> {
  const result = await client.query<GameRow>(
    `SELECT ${GAME_COLUMNS} FROM games
     WHERE id = $1 AND $2 IN (inviter_user_id, invitee_user_id)
     FOR UPDATE`,
    [gameId, userId]
  );
  const row = result.rows[0];
  if (!row) throw new NotFoundError("Game not found");
  return row;
}

function toGame(row: GameRow): Game {
  return {
    id: row.id,
    conversationId: row.conversation_id,
    type: row.game_type,
    status: row.status,
    inviterUserId: row.inviter_user_id,
    inviteeUserId: row.invitee_user_id,
    board: row.board,
    currentTurnUserId: row.current_turn_user_id,
    winnerUserId: row.winner_user_id,
    result: row.status !== "finished" ? null : row.winner_user_id ? "win" : "draw",
    moveCount: row.move_count,
    createdAt: row.created_at.toISOString(),
    updatedAt: row.updated_at.toISOString()
  };
}
