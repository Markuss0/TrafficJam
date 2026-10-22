CREATE TABLE games (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id uuid NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    game_type varchar(16) NOT NULL CHECK (game_type IN ('tic_tac_toe', 'connect_four')),
    inviter_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    invitee_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status varchar(16) NOT NULL DEFAULT 'invited'
        CHECK (status IN ('invited', 'active', 'finished', 'declined', 'cancelled')),
    -- Row by row, "." empty, "1" inviter, "2" invitee.
    board varchar(42) NOT NULL CHECK (board ~ '^[.12]+$'),
    current_turn_user_id uuid REFERENCES users(id) ON DELETE CASCADE,
    winner_user_id uuid REFERENCES users(id) ON DELETE CASCADE,
    move_count integer NOT NULL DEFAULT 0 CHECK (move_count >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (inviter_user_id <> invitee_user_id)
);

CREATE UNIQUE INDEX games_one_open_per_conversation
    ON games (conversation_id)
    WHERE status IN ('invited', 'active');

CREATE INDEX games_conversation_created ON games (conversation_id, created_at DESC);
