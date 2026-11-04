-- New 1:1 chat game "Schiffe versenken": board with the shots of both players ("m", "h", "s"),
-- the fleets stay on the server in `secret` and are never part of the game sent to the apps.
ALTER TABLE games
    DROP CONSTRAINT games_game_type_check,
    DROP CONSTRAINT games_board_check,
    ALTER COLUMN board TYPE varchar(128),
    ADD CONSTRAINT games_game_type_check
        CHECK (game_type IN ('tic_tac_toe', 'connect_four', 'rock_paper_scissors', 'plate_duel', 'jam_quiz', 'battleship')),
    ADD CONSTRAINT games_board_check CHECK (board ~ '^[.12rps0-3hm]+$'),
    ADD COLUMN secret jsonb;
