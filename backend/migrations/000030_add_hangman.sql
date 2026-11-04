-- New 1:1 chat game "Galgenmännchen": board has one cell per letter, the word stays in `secret`.
ALTER TABLE games
    DROP CONSTRAINT games_game_type_check,
    ADD CONSTRAINT games_game_type_check
        CHECK (game_type IN ('tic_tac_toe', 'connect_four', 'rock_paper_scissors', 'plate_duel', 'jam_quiz', 'battleship', 'hangman'));
