ALTER TABLE games
    DROP CONSTRAINT games_game_type_check,
    DROP CONSTRAINT games_board_check,
    ALTER COLUMN game_type TYPE varchar(24),
    ALTER COLUMN board TYPE varchar(64),
    ADD CONSTRAINT games_game_type_check
        CHECK (game_type IN ('tic_tac_toe', 'connect_four', 'rock_paper_scissors', 'plate_duel')),
    -- Turn based games use ".", "1" and "2". Simultaneous games store the two hidden picks
    -- followed by the revealed rounds ("r"/"p"/"s" or answer indexes "0"-"3").
    ADD CONSTRAINT games_board_check CHECK (board ~ '^[.12rps0-3]+$'),
    -- Questions of a plate duel: [{"code","options":[4 names],"answer":index}].
    ADD COLUMN quiz jsonb;

ALTER TABLE messages
    ADD COLUMN kind varchar(8) NOT NULL DEFAULT 'text' CHECK (kind IN ('text', 'system'));

CREATE TABLE conversation_reads (
    conversation_id uuid NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    last_read_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (conversation_id, user_id)
);
