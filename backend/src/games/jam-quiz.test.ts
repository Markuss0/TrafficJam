import assert from "node:assert/strict";
import { test } from "node:test";
import { createJamQuiz, JAM_QUIZ_ROUNDS, SIGNS } from "./jam-quiz.js";
import { applyPick, createRoundBoard, evaluateRounds, scoreRounds } from "./rounds.js";

test("the quiz has 8 questions: 3 brands, 3 capitals, 2 signs, each with 4 different options", () => {
  for (let run = 0; run < 20; run++) {
    const quiz = createJamQuiz();
    assert.equal(quiz.length, JAM_QUIZ_ROUNDS);
    assert.deepEqual(
      ["brand", "capital", "sign"].map((kind) => quiz.filter((question) => question.kind === kind).length),
      [3, 3, 2]
    );
    for (const question of quiz) {
      assert.equal(question.options.length, 4);
      assert.equal(new Set(question.options).size, 4);
      assert.ok(question.answer >= 0 && question.answer < 4);
    }
    assert.equal(new Set(quiz.map((question) => question.prompt)).size, JAM_QUIZ_ROUNDS);
  }
});

test("sign questions use translatable keys, the right meaning is among the options", () => {
  const quiz = createJamQuiz();
  for (const question of quiz.filter((entry) => entry.kind === "sign")) {
    const key = SIGNS.find(([symbol]) => symbol === question.prompt)![1];
    assert.equal(question.options[question.answer], key);
  }
});

test("rounds are scored against the answers; the game ends after the last question", () => {
  const quiz = createJamQuiz();
  let board = createRoundBoard();
  for (const question of quiz) {
    board = applyPick("jam_quiz", board, 1, question.answer);
    board = applyPick("jam_quiz", board, 2, (question.answer + 1) % 4);
  }
  assert.deepEqual(scoreRounds("jam_quiz", board, quiz), [8, 0]);
  assert.deepEqual(evaluateRounds("jam_quiz", board, quiz), { winner: 1, draw: false });
  const halfway = board.slice(0, 2 + 2 * 4);
  assert.deepEqual(evaluateRounds("jam_quiz", halfway, quiz), { winner: null, draw: false });
});
