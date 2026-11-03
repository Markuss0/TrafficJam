-- New 1:1 chat game "Stau-Quiz" (car brands, capitals, traffic signs; questions in `quiz`).
ALTER TABLE games
    DROP CONSTRAINT games_game_type_check,
    ADD CONSTRAINT games_game_type_check
        CHECK (game_type IN ('tic_tac_toe', 'connect_four', 'rock_paper_scissors', 'plate_duel', 'jam_quiz'));
