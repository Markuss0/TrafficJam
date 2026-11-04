-- New 1:1 chat game "Wörter-Kette": the words are kept in `secret`, sent to the apps as `wordChain`.
ALTER TABLE games
    DROP CONSTRAINT games_game_type_check,
    ADD CONSTRAINT games_game_type_check
        CHECK (game_type IN ('tic_tac_toe', 'connect_four', 'rock_paper_scissors', 'plate_duel', 'jam_quiz', 'battleship', 'hangman', 'word_chain'));
