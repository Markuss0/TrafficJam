-- "Stau löst sich auf": set by a member's "Es geht wieder" or when drivers get faster again.
ALTER TABLE jam_groups ADD COLUMN clearing_since timestamptz;

CREATE TABLE jam_clearing_reports (
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (group_id, user_id)
);
