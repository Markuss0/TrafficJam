import assert from "node:assert/strict";
import { test } from "node:test";
import { applyMove, createBoard, evaluateBoard, InvalidMoveError, type TurnGameType as GameType, type Player } from "./logic.js";

function play(type: GameType, moves: number[]): string {
  let board = createBoard(type);
  moves.forEach((move, index) => {
    board = applyMove(type, board, (index % 2 === 0 ? 1 : 2) as Player, move);
  });
  return board;
}

test("new boards are empty and undecided", () => {
  assert.equal(createBoard("tic_tac_toe"), ".........");
  assert.equal(createBoard("connect_four").length, 42);
  assert.deepEqual(evaluateBoard("tic_tac_toe", createBoard("tic_tac_toe")), { winner: null, draw: false });
});

test("tic-tac-toe detects rows, columns and diagonals", () => {
  assert.equal(evaluateBoard("tic_tac_toe", play("tic_tac_toe", [0, 3, 1, 4, 2])).winner, 1);
  assert.equal(evaluateBoard("tic_tac_toe", play("tic_tac_toe", [0, 1, 3, 2, 6])).winner, 1);
  assert.equal(evaluateBoard("tic_tac_toe", play("tic_tac_toe", [1, 0, 2, 4, 3, 8])).winner, 2);
  assert.equal(evaluateBoard("tic_tac_toe", play("tic_tac_toe", [0, 2, 1, 4, 3, 6])).winner, 2);
});

test("tic-tac-toe detects a draw", () => {
  const board = play("tic_tac_toe", [0, 1, 2, 4, 3, 5, 7, 6, 8]);
  assert.deepEqual(evaluateBoard("tic_tac_toe", board), { winner: null, draw: true });
});

test("tic-tac-toe rejects taken and unknown cells", () => {
  const board = play("tic_tac_toe", [4]);
  assert.throws(() => applyMove("tic_tac_toe", board, 2, 4), InvalidMoveError);
  assert.throws(() => applyMove("tic_tac_toe", board, 2, 9), InvalidMoveError);
  assert.throws(() => applyMove("tic_tac_toe", board, 2, 1.5), InvalidMoveError);
});

test("connect four pieces fall to the lowest free row", () => {
  const board = play("connect_four", [3, 3]);
  assert.equal(board[5 * 7 + 3], "1");
  assert.equal(board[4 * 7 + 3], "2");
});

test("connect four detects horizontal, vertical and diagonal lines", () => {
  assert.equal(evaluateBoard("connect_four", play("connect_four", [0, 0, 1, 1, 2, 2, 3])).winner, 1);
  assert.equal(evaluateBoard("connect_four", play("connect_four", [0, 1, 0, 1, 0, 1, 0])).winner, 1);
  const rising = connectFourBoard([[5, 0, "1"], [4, 1, "1"], [3, 2, "1"], [2, 3, "1"]]);
  assert.equal(evaluateBoard("connect_four", rising).winner, 1);
  const falling = connectFourBoard([[2, 3, "2"], [3, 4, "2"], [4, 5, "2"], [5, 6, "2"]]);
  assert.equal(evaluateBoard("connect_four", falling).winner, 2);
});

function connectFourBoard(pieces: Array<[row: number, column: number, player: "1" | "2"]>): string {
  const cells = createBoard("connect_four").split("");
  for (const [row, column, player] of pieces) cells[row * 7 + column] = player;
  return cells.join("");
}

test("connect four rejects full and unknown columns", () => {
  const full = play("connect_four", [0, 0, 0, 0, 0, 0]);
  assert.throws(() => applyMove("connect_four", full, 1, 0), InvalidMoveError);
  assert.throws(() => applyMove("connect_four", full, 1, 7), InvalidMoveError);
});

test("three in a row is not a connect four win", () => {
  assert.equal(evaluateBoard("connect_four", play("connect_four", [0, 6, 1, 6, 2])).winner, null);
});
