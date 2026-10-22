CREATE TABLE user_blocks (
    blocker_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    blocked_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_user_id, blocked_user_id),
    CHECK (blocker_user_id <> blocked_user_id)
);

CREATE INDEX user_blocks_blocked_user_id ON user_blocks (blocked_user_id);

CREATE TABLE user_reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reported_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    conversation_id uuid REFERENCES conversations(id) ON DELETE SET NULL,
    reason varchar(16) NOT NULL
        CHECK (reason IN ('spam', 'harassment', 'inappropriate', 'other')),
    details text CHECK (details IS NULL OR char_length(details) <= 500),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (reporter_user_id <> reported_user_id)
);

CREATE INDEX user_reports_reported_user_created ON user_reports (reported_user_id, created_at DESC);
