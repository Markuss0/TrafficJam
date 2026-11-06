-- Drivers detected in a jam are invited to its group instead of being added automatically.
-- last_seen_at: the detection last found the driver in this jam; the invitation only shows while
-- that is recent. declined_at: "Nein danke", no further invitation to this jam.
CREATE TABLE jam_group_invites (
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now(),
    declined_at timestamptz,
    PRIMARY KEY (group_id, user_id)
);
