import assert from "node:assert/strict";
import { test } from "node:test";
import { createResetCode, InvalidResetCodeError, PasswordResetService } from "./password-reset.js";

function setup(knownUser = true) {
  const mails: Array<{ to: string; text: string }> = [];
  const state = { codeHash: "", attempts: 0, valid: true, passwordChanged: false, sessionsRevoked: false, hasCode: false };
  const pool = {
    query: async (sql: string, values: unknown[]) => {
      if (sql.startsWith("SELECT id FROM users")) return { rows: knownUser ? [{ id: "u1" }] : [] };
      if (sql.includes("INSERT INTO password_reset_codes")) {
        state.codeHash = values[1] as string;
        state.attempts = 0;
        state.hasCode = true;
        return { rows: [] };
      }
      if (sql.startsWith("SELECT code_hash")) {
        return { rows: state.hasCode ? [{ code_hash: state.codeHash, attempts: state.attempts, valid: state.valid }] : [] };
      }
      if (sql.includes("attempts = attempts + 1")) { state.attempts++; return { rows: [] }; }
      if (sql.startsWith("UPDATE users")) { state.passwordChanged = true; return { rows: [] }; }
      if (sql.startsWith("DELETE FROM password_reset_codes")) { state.hasCode = false; return { rows: [] }; }
      if (sql.startsWith("UPDATE auth_sessions")) { state.sessionsRevoked = true; return { rows: [] }; }
      throw new Error(`unexpected query: ${sql}`);
    }
  };
  const service = new PasswordResetService(pool as never, {
    send: async (to, _subject, text) => { mails.push({ to, text }); }
  });
  const sentCode = () => mails.at(-1)!.text.match(/\d{6}/)![0];
  return { service, state, mails, sentCode };
}

test("codes have six digits", () => {
  for (let run = 0; run < 100; run++) assert.match(createResetCode(), /^\d{6}$/);
});

test("the right code sets the password, logs out everywhere and works only once", async () => {
  const { service, state, mails, sentCode } = setup();
  await service.requestReset("a@trafficjam.test");
  assert.equal(mails[0]!.to, "a@trafficjam.test");
  assert.ok(!state.codeHash.includes(sentCode()));
  await service.confirmReset("a@trafficjam.test", sentCode(), "neues-passwort");
  assert.equal(state.passwordChanged, true);
  assert.equal(state.sessionsRevoked, true);
  await assert.rejects(service.confirmReset("a@trafficjam.test", sentCode(), "noch-eins"), InvalidResetCodeError);
});

test("unknown addresses get no mail and no hint", async () => {
  const { service, mails } = setup(false);
  await service.requestReset("nobody@trafficjam.test");
  assert.equal(mails.length, 0);
  await assert.rejects(service.confirmReset("nobody@trafficjam.test", "123456", "x"), InvalidResetCodeError);
});

test("wrong codes are counted and lock the code after five tries", async () => {
  const { service, state, sentCode } = setup();
  await service.requestReset("a@trafficjam.test");
  const right = sentCode();
  const wrong = right === "000000" ? "000001" : "000000";
  for (let attempt = 0; attempt < 5; attempt++) {
    await assert.rejects(service.confirmReset("a@trafficjam.test", wrong, "x"), InvalidResetCodeError);
  }
  await assert.rejects(service.confirmReset("a@trafficjam.test", right, "x"), InvalidResetCodeError);
  assert.equal(state.passwordChanged, false);
});

test("an expired code does not work", async () => {
  const { service, state, sentCode } = setup();
  await service.requestReset("a@trafficjam.test");
  state.valid = false;
  await assert.rejects(service.confirmReset("a@trafficjam.test", sentCode(), "x"), InvalidResetCodeError);
});
