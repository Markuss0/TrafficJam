import { createHash, randomInt, timingSafeEqual } from "node:crypto";
import type { Pool } from "pg";
import type { Mailer } from "../mail/mailer.js";
import { hashPassword } from "./password.js";

const CODE_VALID_MINUTES = 15;
const MAX_ATTEMPTS = 5;

/** The code is wrong, too old or was tried too often. Deliberately not more specific. */
export class InvalidResetCodeError extends Error {}

function hashCode(userId: string, code: string): string {
  return createHash("sha256").update(`${userId}:${code}`).digest("hex");
}

export function createResetCode(): string {
  return String(randomInt(1_000_000)).padStart(6, "0");
}

export interface PasswordResetOperations {
  requestReset(email: string): Promise<void>;
  confirmReset(email: string, code: string, newPassword: string): Promise<void>;
}

export class PasswordResetService implements PasswordResetOperations {
  constructor(
    private readonly pool: Pick<Pool, "query">,
    private readonly mailer: Mailer
  ) {}

  /** Behaves the same for unknown addresses, so nobody can find out who has an account. */
  async requestReset(email: string): Promise<void> {
    const user = await this.findUser(email);
    if (!user) return;
    const code = createResetCode();
    await this.pool.query(
      `INSERT INTO password_reset_codes (user_id, code_hash, expires_at)
       VALUES ($1, $2, now() + make_interval(mins => $3))
       ON CONFLICT (user_id) DO UPDATE SET code_hash = EXCLUDED.code_hash, expires_at = EXCLUDED.expires_at, attempts = 0`,
      [user, hashCode(user, code), CODE_VALID_MINUTES]
    );
    // Not awaited: the answer must not take longer for existing accounts.
    void this.mailer.send(
      email,
      "Traffic Jam: Passwort zurücksetzen / Reset your password",
      `Dein Code / Your code: ${code}\n\nGültig für ${CODE_VALID_MINUTES} Minuten / Valid for ${CODE_VALID_MINUTES} minutes.\n` +
        "Falls du das nicht warst, kannst du diese E-Mail ignorieren. / If this was not you, ignore this e-mail."
    ).catch((error: unknown) => console.error("Could not send password reset mail", error));
  }

  async confirmReset(email: string, code: string, newPassword: string): Promise<void> {
    const user = await this.findUser(email);
    if (!user) throw new InvalidResetCodeError("Invalid code");
    const stored = await this.pool.query<{ code_hash: string; attempts: number; valid: boolean }>(
      "SELECT code_hash, attempts, expires_at > now() AS valid FROM password_reset_codes WHERE user_id = $1",
      [user]
    );
    const row = stored.rows[0];
    if (!row || !row.valid || row.attempts >= MAX_ATTEMPTS) throw new InvalidResetCodeError("Invalid code");
    const expected = Buffer.from(row.code_hash);
    const given = Buffer.from(hashCode(user, code));
    if (expected.length !== given.length || !timingSafeEqual(expected, given)) {
      await this.pool.query("UPDATE password_reset_codes SET attempts = attempts + 1 WHERE user_id = $1", [user]);
      throw new InvalidResetCodeError("Invalid code");
    }
    const passwordHash = await hashPassword(newPassword);
    await this.pool.query("UPDATE users SET password_hash = $2, updated_at = now() WHERE id = $1", [user, passwordHash]);
    await this.pool.query("DELETE FROM password_reset_codes WHERE user_id = $1", [user]);
    // Whoever had the old password is logged out everywhere.
    await this.pool.query("UPDATE auth_sessions SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL", [user]);
  }

  private async findUser(email: string): Promise<string | null> {
    const result = await this.pool.query<{ id: string }>("SELECT id FROM users WHERE lower(email) = lower($1)", [email]);
    return result.rows[0]?.id ?? null;
  }
}
