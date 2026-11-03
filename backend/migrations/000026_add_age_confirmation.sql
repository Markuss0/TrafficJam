-- New accounts confirm "I am at least 16 years old" when registering; the time is stored.
-- Existing accounts stay as they are (NULL = registered before the confirmation existed).
ALTER TABLE users ADD COLUMN age_confirmed_at timestamptz;
