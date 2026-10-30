-- Reports created automatically by the radio filter have no reporting user.
ALTER TABLE user_reports ALTER COLUMN reporter_user_id DROP NOT NULL;
