/** Players move one after another on a shared board. */
export type TurnGameType = "tic_tac_toe" | "connect_four";
/** Both players pick in secret each round; see rounds.ts. */
export type RoundGameType = "rock_paper_scissors" | "plate_duel" | "jam_quiz";
export type GameType = TurnGameType | RoundGameType | "battleship" | "hangman" | "word_chain";

export const GAME_TYPES: readonly GameType[] = ["tic_tac_toe", "connect_four", "rock_paper_scissors", "plate_duel", "jam_quiz", "battleship", "hangman", "word_chain"];

/** Player 1 is the inviter and always starts; player 2 is the invitee. */
export type Player = 1 | 2;

export interface GameOutcome {
  winner: Player | null;
  draw: boolean;
}

interface BoardShape {
  rows: number;
  columns: number;
  lineLength: number;
}

const SHAPES: Record<TurnGameType, BoardShape> = {
  tic_tac_toe: { rows: 3, columns: 3, lineLength: 3 },
  connect_four: { rows: 6, columns: 7, lineLength: 4 }
};

export const EMPTY_CELL = ".";

export class InvalidMoveError extends Error {}

export function isGameType(value: unknown): value is GameType {
  return GAME_TYPES.includes(value as GameType);
}

export function isTurnGame(type: GameType): type is TurnGameType {
  return type === "tic_tac_toe" || type === "connect_four";
}

export function isRoundGame(type: GameType): type is RoundGameType {
  return type === "rock_paper_scissors" || type === "plate_duel" || type === "jam_quiz";
}

/** Boards are stored row by row (row 0 at the top) as a string of ".", "1" and "2". */
export function createBoard(type: TurnGameType): string {
  const shape = SHAPES[type];
  return EMPTY_CELL.repeat(shape.rows * shape.columns);
}

/**
 * Applies a move and returns the new board. Tic-Tac-Toe moves are cell indexes (0-8),
 * Connect Four moves are column indexes (0-6) and the piece falls to the lowest free row.
 */
export function applyMove(type: TurnGameType, board: string, player: Player, move: number): string {
  const shape = SHAPES[type];
  if (board.length !== shape.rows * shape.columns) throw new InvalidMoveError("Board has an invalid size");
  if (!Number.isInteger(move)) throw new InvalidMoveError("Move must be an integer");

  let cell: number;
  if (type === "tic_tac_toe") {
    if (move < 0 || move >= board.length) throw new InvalidMoveError("Cell does not exist");
    cell = move;
  } else {
    if (move < 0 || move >= shape.columns) throw new InvalidMoveError("Column does not exist");
    cell = -1;
    for (let row = shape.rows - 1; row >= 0; row--) {
      const candidate = row * shape.columns + move;
      if (board[candidate] === EMPTY_CELL) {
        cell = candidate;
        break;
      }
    }
    if (cell < 0) throw new InvalidMoveError("Column is full");
  }
  if (board[cell] !== EMPTY_CELL) throw new InvalidMoveError("Cell is already taken");
  return board.slice(0, cell) + String(player) + board.slice(cell + 1);
}

export function evaluateBoard(type: TurnGameType, board: string): GameOutcome {
  const { rows, columns, lineLength } = SHAPES[type];
  const directions = [[0, 1], [1, 0], [1, 1], [1, -1]] as const;
  for (let row = 0; row < rows; row++) {
    for (let column = 0; column < columns; column++) {
      const owner = board[row * columns + column];
      if (owner !== "1" && owner !== "2") continue;
      for (const [rowStep, columnStep] of directions) {
        let length = 1;
        while (length < lineLength) {
          const nextRow = row + rowStep * length;
          const nextColumn = column + columnStep * length;
          if (nextRow < 0 || nextRow >= rows || nextColumn < 0 || nextColumn >= columns) break;
          if (board[nextRow * columns + nextColumn] !== owner) break;
          length++;
        }
        if (length === lineLength) return { winner: owner === "1" ? 1 : 2, draw: false };
      }
    }
  }
  return { winner: null, draw: !board.includes(EMPTY_CELL) };
}
