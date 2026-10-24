import assert from "node:assert/strict";
import { test } from "node:test";
import { InvalidMoveError, type Player, type RoundGameType } from "./logic.js";
import {
  applyPick,
  completedRounds,
  createQuiz,
  createRoundBoard,
  evaluateRounds,
  maskPendingPicks,
  PLATE_DUEL_ROUNDS,
  type QuizQuestion,
  scoreRounds
} from "./rounds.js";
import { PLATE_CODES } from "./plates.js";

const ROCK = 0;
const PAPER = 1;
const SCISSORS = 2;

function playRounds(type: RoundGameType, rounds: Array<[number, number]>, quiz: QuizQuestion[] | null = null) {
  let board = createRoundBoard();
  for (const [first, second] of rounds) {
    board = applyPick(type, board, 1 as Player, first);
    board = applyPick(type, board, 2 as Player, second);
  }
  return { board, outcome: evaluateRounds(type, board, quiz) };
}

test("a round is only revealed after both players picked", () => {
  const afterFirst = applyPick("rock_paper_scissors", createRoundBoard(), 1, ROCK);
  assert.equal(afterFirst, "r.");
  assert.equal(completedRounds(afterFirst), 0);
  assert.equal(maskPendingPicks(afterFirst), "x.");
  const afterBoth = applyPick("rock_paper_scissors", afterFirst, 2, PAPER);
  assert.equal(afterBoth, "..rp");
  assert.equal(completedRounds(afterBoth), 1);
});

test("a player cannot pick twice in one round or pick something unknown", () => {
  const board = applyPick("rock_paper_scissors", createRoundBoard(), 2, SCISSORS);
  assert.throws(() => applyPick("rock_paper_scissors", board, 2, ROCK), InvalidMoveError);
  assert.throws(() => applyPick("rock_paper_scissors", board, 1, 3), InvalidMoveError);
  assert.throws(() => applyPick("plate_duel", createRoundBoard(), 1, 4), InvalidMoveError);
});

test("rock-paper-scissors ends when someone has three wins, draws do not count", () => {
  const running = playRounds("rock_paper_scissors", [[ROCK, SCISSORS], [ROCK, ROCK], [PAPER, ROCK]]);
  assert.deepEqual(scoreRounds("rock_paper_scissors", running.board, null), [2, 0]);
  assert.deepEqual(running.outcome, { winner: null, draw: false });

  const finished = playRounds("rock_paper_scissors", [
    [ROCK, PAPER], [SCISSORS, PAPER], [PAPER, SCISSORS], [ROCK, ROCK], [SCISSORS, ROCK]
  ]);
  assert.deepEqual(scoreRounds("rock_paper_scissors", finished.board, null), [1, 3]);
  assert.deepEqual(finished.outcome, { winner: 2, draw: false });
});

test("plate duel scores correct answers and ends after six questions", () => {
  const quiz = createQuiz();
  assert.equal(quiz.length, PLATE_DUEL_ROUNDS);
  for (const question of quiz) {
    assert.equal(question.options.length, 4);
    assert.equal(new Set(question.options).size, 4);
    assert.ok(question.answer >= 0 && question.answer < 4);
  }
  assert.equal(new Set(quiz.map((question) => `${question.country}:${question.code}`)).size, PLATE_DUEL_ROUNDS);

  const rounds = quiz.map((question, index): [number, number] =>
    [question.answer, index < 2 ? question.answer : (question.answer + 1) % 4]);
  const { board, outcome } = playRounds("plate_duel", rounds, quiz);
  assert.deepEqual(scoreRounds("plate_duel", board, quiz), [6, 2]);
  assert.deepEqual(outcome, { winner: 1, draw: false });

  const halfway = playRounds("plate_duel", rounds.slice(0, 3), quiz);
  assert.deepEqual(halfway.outcome, { winner: null, draw: false });
});

test("plate tables have unique codes and names per country and enough entries for four options", () => {
  for (const [country, entries] of Object.entries(PLATE_CODES)) {
    assert.ok(entries.length >= 6, `${country} needs at least 6 entries`);
    assert.equal(new Set(entries.map(([code]) => code)).size, entries.length, `${country} codes`);
    assert.equal(new Set(entries.map(([, name]) => name)).size, entries.length, `${country} names`);
  }
});

test("plate duel is half Austrian and answers come from the same country", () => {
  for (let run = 0; run < 50; run++) {
    const quiz = createQuiz();
    assert.equal(quiz.filter((question) => question.country === "A").length, 3);
    for (const question of quiz) {
      const names = PLATE_CODES[question.country].map(([, name]) => name);
      assert.ok(question.options.every((option) => names.includes(option)));
      assert.equal(PLATE_CODES[question.country].find(([code]) => code === question.code)?.[1],
        question.options[question.answer]);
    }
  }
});
