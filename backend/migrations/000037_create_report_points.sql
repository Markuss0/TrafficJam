-- One point per confirmation of a traffic report. Kept after the report itself is deleted, so no
-- foreign key to traffic_reports; goes with the account of the reporter or the voter.
CREATE TABLE report_points (
    report_id uuid NOT NULL,
    reporter_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    voter_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    report_type varchar(16) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (report_id, voter_user_id)
);

CREATE INDEX report_points_reporter ON report_points (reporter_user_id, created_at);
