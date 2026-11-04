-- "Stau-Tipp": members guess in how many minutes the jam is over; one guess per member and jam.
-- The guesses are removed when the winner is announced, a new jam in the same group starts fresh.
CREATE TABLE jam_bets (
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    minutes integer NOT NULL CHECK (minutes BETWEEN 1 AND 600),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (group_id, user_id)
);
