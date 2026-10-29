-- Optional "Ich spreche": up to 6 ISO 639-1 language codes, shown to others as short codes (DE EN HR).
ALTER TABLE profiles
    ADD COLUMN spoken_languages varchar(2)[] NOT NULL DEFAULT '{}',
    ADD CONSTRAINT profiles_spoken_languages_count CHECK (cardinality(spoken_languages) <= 6);
