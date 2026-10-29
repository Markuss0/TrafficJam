-- Moderation: strikes from the chat filter or confirmed reports lead to warning, 1 h mute,
-- 24 h mute and finally a ban that only the admin (George) decides.
ALTER TABLE users
    ADD COLUMN muted_until timestamptz,
    ADD COLUMN banned_at timestamptz;

CREATE TABLE user_strikes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source varchar(16) NOT NULL CHECK (source IN ('filter', 'report', 'admin')),
    reason varchar(200),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX user_strikes_user_created ON user_strikes (user_id, created_at DESC);

-- Where the report was made, and how the admin decided.
ALTER TABLE user_reports
    ADD COLUMN context varchar(16) CHECK (context IS NULL OR context IN ('chat', 'map', 'radio', 'jam', 'traffic_report')),
    ADD COLUMN resolved_at timestamptz,
    ADD COLUMN resolution varchar(16) CHECK (resolution IS NULL OR resolution IN ('dismissed', 'strike', 'ban'));

CREATE INDEX user_reports_open ON user_reports (created_at) WHERE resolved_at IS NULL;
