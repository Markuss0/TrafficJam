-- Thumbs up or down between drivers who had contact. One rating per pair, it can be changed or taken back.
-- Every rating needs a short comment (10-200 characters). Comment and reason are only for the admin. disputed_at: the rated driver asked for a check;
-- reviewed_at: the admin kept it, so it no longer shows up for review.
CREATE TABLE driver_ratings (
    id uuid NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    rater_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rated_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    value smallint NOT NULL CHECK (value IN (-1, 1)),
    reason varchar(20) CHECK (reason IN ('unfriendly', 'spam', 'false_reports', 'harassment', 'other')),
    comment varchar(200) NOT NULL CHECK (char_length(comment) >= 10),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    disputed_at timestamptz,
    reviewed_at timestamptz,
    PRIMARY KEY (rater_user_id, rated_user_id),
    CHECK (rater_user_id <> rated_user_id),
    CHECK ((value = -1) = (reason IS NOT NULL))
);

CREATE INDEX driver_ratings_rated ON driver_ratings (rated_user_id);
CREATE INDEX driver_ratings_rater_updated ON driver_ratings (rater_user_id, updated_at);
