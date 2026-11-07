-- "Passwort vergessen": at most one open code per account, only its hash is stored.
CREATE TABLE password_reset_codes (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    code_hash varchar(64) NOT NULL,
    expires_at timestamptz NOT NULL,
    attempts smallint NOT NULL DEFAULT 0
);
