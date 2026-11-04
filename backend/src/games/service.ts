import { DatabaseError, type Pool, type PoolClient } from "pg";
import { createJamQuiz } from "./jam-quiz.js";
import type { AuthOperations } from "../auth/types.js";
import { requireConversationPartner } from "../chat/service.js";
import { NotFoundError } from "../chat/types.js";
import type { RealtimeEventBus } from "../realtime/events.js";
import type { ChatMessage } from "../chat/types.js";
import { applyMove, createBoard, evaluateBoard, type GameType, InvalidMoveError, isRoundGame, type Player } from "./logic.js";
import { applyShot, type BattleshipSecret, createBattleshipBoard, createBattleshipSecret, evaluateBattleship } from "./battleship.js";
import {
  applyGuess,
  createHangmanBoard,
  HANGMAN_MAX_WRONG,
  type HangmanSecret,
  hangmanWrongGuesses,
  isHangmanSolved,
  maskHangmanWord,
  normalizeHangmanWord
} from "./hangman.js";
import {
  addChainWord,
  requiredLetter,
  secondsLeft,
  WORD_CHAIN_MAX_WORDS,
  WORD_CHAIN_SECONDS,
  type WordChainSecret
} from "./word-chain.js";
import {
  applyPick,
  completedRounds,
  createQuiz,
  createRoundBoard,
  evaluateRounds,
  maskPendingPicks,
  type QuizQuestion,
  scoreRounds
} from "./rounds.js";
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
  quiz: QuizQuestion[] | null;
  /** Battleship fleets, the Galgenmännchen word or the Wörter-Kette words: never sent as they are. */
  secret: BattleshipSecret | HangmanSecret | WordChainSecret | null;
  created_at: Date;
  updated_at: Date;
}

const GAME_COLUMNS = `id, conversation_id, game_type, status, inviter_user_id, invitee_user_id, board,
  current_turn_user_id, winner_user_id, move_count, quiz, secret, created_at, updated_at`;

const GAME_NAMES: Record<GameType, string> = {
  tic_tac_toe: "Tic-Tac-Toe",
  connect_four: "Vier gewinnt",
  rock_paper_scissors: "Schere, Stein, Papier",
  plate_duel: "Kennzeichen-Duell",
  jam_quiz: "Stau-Quiz",
  battleship: "Schiffe versenken",
  hangman: "Galgenmännchen",
  word_chain: "Wörter-Kette"
};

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

  async inviteToGame(accessToken: string, conversationId: string, type: GameType, word?: unknown): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    const inviteeUserId = await requireConversationPartner(this.pool, user.id, conversationId);
    const hangmanSecret: HangmanSecret | null = type === "hangman" ? { word: normalizeHangmanWord(word) } : null;
    try {
      const result = await this.pool.query<GameRow>(
        `INSERT INTO games (conversation_id, game_type, inviter_user_id, invitee_user_id, board, quiz, secret)
         VALUES ($1, $2, $3, $4, $5, $6, $7)
         RETURNING ${GAME_COLUMNS}`,
        [
          conversationId, type, user.id, inviteeUserId,
          type === "battleship" ? createBattleshipBoard()
            : type === "hangman" ? createHangmanBoard()
              : type === "word_chain" ? "."
              : isRoundGame(type) ? createRoundBoard() : createBoard(type),
          type === "plate_duel" ? JSON.stringify(createQuiz())
            : type === "jam_quiz" ? JSON.stringify(createJamQuiz()) : null,
          type === "battleship" ? JSON.stringify(createBattleshipSecret())
            : hangmanSecret ? JSON.stringify(hangmanSecret)
              : type === "word_chain" ? JSON.stringify({ words: [] }) : null
        ]
      );
      const game = toGame(result.rows[0]!);
      this.realtimeEvents?.publishGameUpdated({ game, actorUsername: user.displayName, invited: true });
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
    return this.updateLocked(gameId, user.id, user.displayName, (row) => {
      if (row.status !== "invited") throw new GameStateError("Game is not waiting for an answer");
      if (row.invitee_user_id !== user.id) throw new GameStateError("Only the invited player can answer");
      if (!accept) return { status: "declined", current_turn_user_id: null };
      // Round games have no turns: both players pick at the same time. In Galgenmännchen only the invitee guesses.
      if (row.game_type === "hangman") return { status: "active", current_turn_user_id: row.invitee_user_id };
      return { status: "active", current_turn_user_id: isRoundGame(row.game_type) ? null : row.inviter_user_id };
    });
  }

  async makeMove(accessToken: string, gameId: string, move: number): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.displayName, (row) => {
      if (row.status !== "active") throw new GameStateError("Game is not active");
      const player: Player = row.inviter_user_id === user.id ? 1 : 2;
      const type = row.game_type;
      if (type === "battleship") {
        if (row.current_turn_user_id !== user.id) throw new GameStateError("It is not your turn");
        const shot = applyShot(row.board, row.secret as BattleshipSecret, player, move);
        const outcome = evaluateBattleship(shot.board);
        const finished = outcome.winner !== null;
        const opponent = player === 1 ? row.invitee_user_id : row.inviter_user_id;
        return {
          board: shot.board,
          move_count: row.move_count + 1,
          status: finished ? "finished" : "active",
          winner_user_id: finished ? user.id : null,
          // A hit earns another shot.
          current_turn_user_id: finished ? null : shot.hit ? user.id : opponent
        };
      }
      if (type === "word_chain") throw new InvalidMoveError("Words are played with playWord");
      if (type === "hangman") {
        if (row.current_turn_user_id !== user.id) throw new GameStateError("It is not your turn");
        const secret = row.secret as HangmanSecret;
        const board = applyGuess(row.board, secret, move);
        const solved = isHangmanSolved(board, secret);
        const finished = solved || hangmanWrongGuesses(board) >= HANGMAN_MAX_WRONG;
        return {
          board,
          move_count: row.move_count + 1,
          status: finished ? "finished" : "active",
          winner_user_id: !finished ? null : solved ? row.invitee_user_id : row.inviter_user_id,
          current_turn_user_id: finished ? null : user.id
        };
      }
      if (isRoundGame(type)) {
        const board = applyPick(type, row.board, player, move);
        const outcome = evaluateRounds(type, board, row.quiz);
        const finished = outcome.winner !== null || outcome.draw;
        return {
          board,
          move_count: row.move_count + 1,
          status: finished ? "finished" : "active",
          winner_user_id: outcome.winner === null
            ? null
            : outcome.winner === 1 ? row.inviter_user_id : row.invitee_user_id,
          current_turn_user_id: null
        };
      }
      if (row.current_turn_user_id !== user.id) throw new GameStateError("It is not your turn");
      const board = applyMove(type, row.board, player, move);
      const outcome = evaluateBoard(type, board);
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

  async playWord(accessToken: string, gameId: string, word: unknown): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.displayName, (row) => {
      if (row.game_type !== "word_chain" || row.status !== "active") throw new GameStateError("Game is not active");
      if (row.current_turn_user_id !== user.id) throw new GameStateError("It is not your turn");
      const opponent = row.inviter_user_id === user.id ? row.invitee_user_id : row.inviter_user_id;
      // Too late: the word does not count any more.
      if (secondsLeft(row.updated_at) === 0) {
        return { status: "finished", winner_user_id: opponent, current_turn_user_id: null };
      }
      const words = addChainWord((row.secret as WordChainSecret).words, word);
      const finished = words.length >= WORD_CHAIN_MAX_WORDS;
      return {
        secret: { words },
        move_count: row.move_count + 1,
        status: finished ? "finished" : "active",
        current_turn_user_id: finished ? null : opponent
      };
    });
  }

  async claimTimeout(accessToken: string, gameId: string): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.displayName, (row) => {
      if (row.game_type !== "word_chain" || row.status !== "active") throw new GameStateError("Game is not active");
      if (secondsLeft(row.updated_at) > 0) throw new GameStateError("There is still time left");
      return {
        status: "finished",
        winner_user_id: row.current_turn_user_id === row.inviter_user_id ? row.invitee_user_id : row.inviter_user_id,
        current_turn_user_id: null
      };
    }, { skipBlockCheck: true });
  }

  /** Battleship: only the asking player's own ships. */
  async getOwnShips(accessToken: string, gameId: string): Promise<number[]> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<GameRow>(
      `SELECT ${GAME_COLUMNS} FROM games WHERE id = $1 AND $2 IN (inviter_user_id, invitee_user_id)`,
      [gameId, user.id]
    );
    const row = result.rows[0];
    if (!row) throw new NotFoundError("Game not found");
    if (!row.secret || !("ships" in row.secret)) return [];
    return row.secret.ships[row.inviter_user_id === user.id ? 0 : 1].flat();
  }

  async getOwnWord(accessToken: string, gameId: string): Promise<string | null> {
    const user = await this.auth.getProfile(accessToken);
    const result = await this.pool.query<GameRow>(
      `SELECT ${GAME_COLUMNS} FROM games WHERE id = $1 AND inviter_user_id = $2`,
      [gameId, user.id]
    );
    const row = result.rows[0];
    if (!row) throw new NotFoundError("Game not found");
    return row.secret && "word" in row.secret ? row.secret.word : null;
  }

  async endGame(accessToken: string, gameId: string): Promise<Game> {
    const user = await this.auth.getProfile(accessToken);
    return this.updateLocked(gameId, user.id, user.displayName, (row) => {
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
    let resultMessage: { message: ChatMessage; recipientUserId: string } | null = null;
    try {
      await client.query("BEGIN");
      const row = await lockGame(client, gameId, userId);
      if (!options.skipBlockCheck) await requireConversationPartner(client, userId, row.conversation_id);
      const updates = change(row);
      const next = { ...row, ...updates };
      const result = await client.query<GameRow>(
        `UPDATE games
         SET status = $2, board = $3, current_turn_user_id = $4, winner_user_id = $5,
             move_count = $6, secret = $7, updated_at = now()
         WHERE id = $1
         RETURNING ${GAME_COLUMNS}`,
        [
          gameId, next.status, next.board, next.current_turn_user_id, next.winner_user_id, next.move_count,
          next.secret ? JSON.stringify(next.secret) : null
        ]
      );
      const stored = result.rows[0]!;
      if (row.status !== "finished" && stored.status === "finished") {
        resultMessage = await insertResultMessage(client, stored, userId);
      }
      await client.query("COMMIT");
      game = toGame(stored);
    } catch (error) {
      await client.query("ROLLBACK");
      throw error;
    } finally {
      client.release();
    }
    this.realtimeEvents?.publishGameUpdated({ game, actorUsername: username, invited: false });
    if (resultMessage) {
      this.realtimeEvents?.publishMessageCreated({ ...resultMessage, senderUsername: username });
    }
    return game;
  }
}

/** Writes the result of a finished game as a system message into the conversation. */
async function insertResultMessage(
  client: PoolClient,
  row: GameRow,
  actorUserId: string
): Promise<{ message: ChatMessage; recipientUserId: string }> {
  const names = await client.query<{ user_id: string; username: string }>(
    "SELECT user_id, COALESCE(nickname, username) AS username FROM profiles WHERE user_id = ANY($1::uuid[])",
    [[row.inviter_user_id, row.invitee_user_id]]
  );
  const nameOf = (id: string) => names.rows.find((entry) => entry.user_id === id)?.username ?? "?";
  const name = GAME_NAMES[row.game_type];
  let score = "";
  if (isRoundGame(row.game_type)) {
    const [inviter, invitee] = scoreRounds(row.game_type, row.board, row.quiz);
    const winnerIsInvitee = row.winner_user_id === row.invitee_user_id;
    score = winnerIsInvitee ? ` ${invitee}:${inviter}` : ` ${inviter}:${invitee}`;
  }
  let body: string;
  let systemCode: string;
  let systemArgs: Record<string, string>;
  if (row.winner_user_id) {
    const loser = row.winner_user_id === row.inviter_user_id ? row.invitee_user_id : row.inviter_user_id;
    body = `${name}: ${nameOf(row.winner_user_id)} gewinnt${score} gegen ${nameOf(loser)}`;
    systemCode = "game_won";
    systemArgs = { game: row.game_type, winner: nameOf(row.winner_user_id), loser: nameOf(loser), score: score.trim() };
  } else {
    body = `${name}: Unentschieden${score}`;
    systemCode = "game_draw";
    systemArgs = { game: row.game_type, score: score.trim() };
  }
  const inserted = await client.query<{ id: string; created_at: Date }>(
    `WITH inserted AS (
       INSERT INTO messages (conversation_id, sender_user_id, body, kind, system_code, system_args)
       VALUES ($1, $2, $3, 'system', $4, $5)
       RETURNING id, created_at
     ), touched AS (
       UPDATE conversations SET last_message_at = (SELECT created_at FROM inserted) WHERE id = $1
     )
     SELECT * FROM inserted`,
    [row.conversation_id, actorUserId, body, systemCode, JSON.stringify(systemArgs)]
  );
  return {
    recipientUserId: actorUserId === row.inviter_user_id ? row.invitee_user_id : row.inviter_user_id,
    message: {
      id: inserted.rows[0]!.id,
      conversationId: row.conversation_id,
      senderUserId: actorUserId,
      body,
      kind: "system",
      voiceDurationMs: null,
      systemCode,
      systemArgs,
      createdAt: inserted.rows[0]!.created_at.toISOString()
    }
  };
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
    board: isRoundGame(row.game_type) ? maskPendingPicks(row.board) : row.board,
    scores: toScores(row),
    quiz: row.quiz?.map((question, index) => ({
      ...("kind" in question
        ? { kind: question.kind, prompt: question.prompt }
        : { country: question.country ?? "A", code: question.code }),
      options: question.options,
      answer: index < completedRounds(row.board) ? question.answer : null
    })) ?? null,
    hangman: toHangman(row),
    wordChain: toWordChain(row),
    currentTurnUserId: row.current_turn_user_id,
    winnerUserId: row.winner_user_id,
    result: row.status !== "finished" ? null : row.winner_user_id ? "win" : "draw",
    moveCount: row.move_count,
    createdAt: row.created_at.toISOString(),
    updatedAt: row.updated_at.toISOString()
  };
}

function toHangman(row: GameRow): NonNullable<Game["hangman"]> | null {
  if (row.game_type !== "hangman") return null;
  const secret = row.secret as HangmanSecret;
  return {
    masked: maskHangmanWord(row.board, secret),
    maxWrong: HANGMAN_MAX_WRONG,
    word: row.status === "finished" ? secret.word : null
  };
}

function toWordChain(row: GameRow): NonNullable<Game["wordChain"]> | null {
  if (row.game_type !== "word_chain") return null;
  const { words } = row.secret as WordChainSecret;
  return {
    words,
    requiredLetter: requiredLetter(words),
    secondsPerMove: WORD_CHAIN_SECONDS,
    secondsLeft: row.status === "active" ? secondsLeft(row.updated_at) : null
  };
}

function toScores(row: GameRow): Game["scores"] {
  if (!isRoundGame(row.game_type)) return null;
  const [inviter, invitee] = scoreRounds(row.game_type, row.board, row.quiz);
  return { inviter, invitee };
}
