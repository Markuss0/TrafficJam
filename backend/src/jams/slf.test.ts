import assert from "node:assert/strict";
import { test } from "node:test";
import { InvalidWordError } from "../games/words.js";
import { normalizeSlfAnswers, pickSlfLetter, scoreSlf, type SlfAnswers } from "./slf.js";

const answers = (city: string | null, country: string | null, river: string | null): SlfAnswers => ({ city, country, river });

test("the letter is always one that works for all categories", () => {
  for (let run = 0; run < 200; run++) assert.match(pickSlfLetter(), /^[ABCDEFGHIKLMNOPRSTUVW]$/);
});

test("answers are cleaned up, empty ones stay empty", () => {
  assert.deepEqual(normalizeSlfAnswers({ city: "  Rio  de Janeiro ", country: "Rumänien", river: "" }, "R"), answers("Rio de Janeiro", "Rumänien", null));
  assert.deepEqual(normalizeSlfAnswers({}, "R"), answers(null, null, null));
});

test("accented first letters count as their base letter", () => {
  assert.equal(normalizeSlfAnswers({ city: "Österreich" }, "O").city, "Österreich");
  assert.equal(normalizeSlfAnswers({ city: "łódź" }, "L").city, "łódź");
});

test("wrong letter, bad characters, length and insults are rejected", () => {
  for (const city of ["Wien", "R", "R2D2", `R${"a".repeat(40)}`, 5]) {
    assert.throws(() => normalizeSlfAnswers({ city }, "R"), InvalidWordError, String(city));
  }
  assert.throws(() => normalizeSlfAnswers({ river: "Arschloch" }, "A"), InvalidWordError);
});

test("own answers give 2 points, shared answers 1, empty answers none", () => {
  assert.deepEqual(
    scoreSlf([
      answers("Berlin", "Belgien", "Bober"),
      answers("Berlin", "Bulgarien", null),
      answers("BERLIN", "Bélgien", null)
    ]),
    [1 + 1 + 2, 1 + 2, 1 + 1]
  );
  assert.deepEqual(scoreSlf([answers("Wien", null, null)]), [2]);
  assert.deepEqual(scoreSlf([]), []);
});
