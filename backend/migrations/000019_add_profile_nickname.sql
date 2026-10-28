-- Optional nickname shown to others instead of the username (not unique, 2 to 20 characters).
ALTER TABLE profiles
    ADD COLUMN nickname varchar(20),
    ADD CONSTRAINT profiles_nickname_length
        CHECK (nickname IS NULL OR char_length(nickname) BETWEEN 2 AND 20);
