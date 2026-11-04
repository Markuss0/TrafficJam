import assert from "node:assert/strict";
import { test } from "node:test";
import { applyShot, createBattleshipBoard, createBattleshipSecret, evaluateBattleship, FLEET, FLEET_CELLS, GRID_SIZE, placeFleet, type BattleshipSecret } from "./battleship.js";
import { InvalidMoveError } from "./logic.js";

test("the fleet fits the grid, ships are straight and never touch", () => {
  for (let run = 0; run < 200; run++) {
    const ships = placeFleet();
    assert.deepEqual(ships.map((ship) => ship.length), FLEET);
    const cells = ships.flat();
    assert.equal(new Set(cells).size, FLEET_CELLS);
    assert.ok(cells.every((cell) => cell >= 0 && cell < GRID_SIZE * GRID_SIZE));
    for (const ship of ships) {
      const rows = new Set(ship.map((cell) => Math.floor(cell / GRID_SIZE)));
      const columns = new Set(ship.map((cell) => cell % GRID_SIZE));
      assert.ok(rows.size === 1 || columns.size === 1);
    }
    ships.forEach((ship, index) => {
      for (const other of ships.slice(index + 1)) {
        for (const a of ship) for (const b of other) {
          const distance = Math.max(
            Math.abs(Math.floor(a / GRID_SIZE) - Math.floor(b / GRID_SIZE)),
            Math.abs(a % GRID_SIZE - b % GRID_SIZE)
          );
          assert.ok(distance > 1);
        }
      }
    });
  }
});

const secret: BattleshipSecret = { ships: [[[0, 1]], [[10, 11], [20]]] };

test("shots mark miss, hit and sunk only on the shooter's side", () => {
  let result = applyShot(createBattleshipBoard(), secret, 1, 63);
  assert.equal(result.hit, false);
  assert.equal(result.board[63], "m");
  result = applyShot(result.board, secret, 1, 10);
  assert.equal(result.hit, true);
  assert.equal(result.board[10], "h");
  result = applyShot(result.board, secret, 1, 11);
  assert.equal(result.board[10], "s");
  assert.equal(result.board[11], "s");
  assert.equal(result.board.slice(64), ".".repeat(64));
  const second = applyShot(result.board, secret, 2, 0);
  assert.equal(second.board[64], "h");
});

test("invalid shots are rejected", () => {
  const board = applyShot(createBattleshipBoard(), secret, 1, 5).board;
  assert.throws(() => applyShot(board, secret, 1, 5), InvalidMoveError);
  assert.throws(() => applyShot(board, secret, 1, 64), InvalidMoveError);
  assert.throws(() => applyShot(board, secret, 1, -1), InvalidMoveError);
});

test("a player wins with the whole enemy fleet sunk", () => {
  const full = createBattleshipSecret();
  let board = createBattleshipBoard();
  const cells = full.ships[1].flat();
  cells.slice(0, -1).forEach((cell) => { board = applyShot(board, full, 1, cell).board; });
  assert.deepEqual(evaluateBattleship(board), { winner: null, draw: false });
  board = applyShot(board, full, 1, cells.at(-1)!).board;
  assert.deepEqual(evaluateBattleship(board), { winner: 1, draw: false });
});
