import { randomInt } from "node:crypto";
import { InvalidMoveError, type GameOutcome, type Player } from "./logic.js";

/**
 * Battleship ("Schiffe versenken") on 8 x 8 cells. The server places both fleets at random and keeps
 * them secret (column `secret`); the public board only holds the shots.
 * Board: 64 cells with the shots of player 1 (on player 2's water), then 64 with those of player 2.
 * "." not shot, "m" miss, "h" hit, "s" hit and the whole ship is sunk.
 */
export const GRID_SIZE = 8;
const CELLS = GRID_SIZE * GRID_SIZE;
export const FLEET = [4, 3, 3, 2, 2];
export const FLEET_CELLS = FLEET.reduce((sum, length) => sum + length, 0);

/** Ships as lists of cell indexes, for player 1 and player 2. */
export interface BattleshipSecret {
  ships: [number[][], number[][]];
}

export function createBattleshipBoard(): string {
  return ".".repeat(CELLS * 2);
}

export function createBattleshipSecret(random: (maximum: number) => number = randomInt): BattleshipSecret {
  return { ships: [placeFleet(random), placeFleet(random)] };
}

/** Ships never touch each other, not even at the corners. */
export function placeFleet(random: (maximum: number) => number = randomInt): number[][] {
  for (;;) {
    const blocked = new Set<number>();
    const ships: number[][] = [];
    for (const length of FLEET) {
      const ship = placeShip(length, blocked, random);
      if (!ship) break;
      ships.push(ship);
      for (const cell of ship) for (const near of surroundings(cell)) blocked.add(near);
    }
    if (ships.length === FLEET.length) return ships;
  }
}

function placeShip(length: number, blocked: Set<number>, random: (maximum: number) => number): number[] | null {
  for (let attempt = 0; attempt < 100; attempt++) {
    const horizontal = random(2) === 0;
    const row = random(horizontal ? GRID_SIZE : GRID_SIZE - length + 1);
    const column = random(horizontal ? GRID_SIZE - length + 1 : GRID_SIZE);
    const cells = Array.from({ length }, (_, index) =>
      horizontal ? row * GRID_SIZE + column + index : (row + index) * GRID_SIZE + column
    );
    if (cells.every((cell) => !blocked.has(cell))) return cells;
  }
  return null;
}

function surroundings(cell: number): number[] {
  const row = Math.floor(cell / GRID_SIZE);
  const column = cell % GRID_SIZE;
  const cells: number[] = [];
  for (let r = Math.max(0, row - 1); r <= Math.min(GRID_SIZE - 1, row + 1); r++) {
    for (let c = Math.max(0, column - 1); c <= Math.min(GRID_SIZE - 1, column + 1); c++) cells.push(r * GRID_SIZE + c);
  }
  return cells;
}

/** Fires at `cell`; the shooter's own part of the board changes. */
export function applyShot(board: string, secret: BattleshipSecret, player: Player, cell: number): { board: string; hit: boolean } {
  if (!Number.isInteger(cell) || cell < 0 || cell >= CELLS) throw new InvalidMoveError("Cell does not exist");
  const offset = player === 1 ? 0 : CELLS;
  const shots = board.slice(offset, offset + CELLS).split("");
  if (shots[cell] !== ".") throw new InvalidMoveError("Already shot at this cell");
  const enemyShips = secret.ships[player === 1 ? 1 : 0];
  const ship = enemyShips.find((cells) => cells.includes(cell));
  shots[cell] = ship ? "h" : "m";
  if (ship && ship.every((part) => shots[part] === "h")) for (const part of ship) shots[part] = "s";
  const updated = shots.join("");
  return {
    board: player === 1 ? updated + board.slice(CELLS) : board.slice(0, CELLS) + updated,
    hit: ship !== undefined
  };
}

export function evaluateBattleship(board: string): GameOutcome {
  const sunk = (part: string) => part.split("").filter((shot) => shot === "s").length;
  if (sunk(board.slice(0, CELLS)) === FLEET_CELLS) return { winner: 1, draw: false };
  if (sunk(board.slice(CELLS)) === FLEET_CELLS) return { winner: 2, draw: false };
  return { winner: null, draw: false };
}
