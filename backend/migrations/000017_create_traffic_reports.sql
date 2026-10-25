-- Traffic reports (accident, roadworks, ...). Only a coarse (about 100 m) position and the
-- reporter's rounded direction are stored; the photo lives in REPORT_PHOTO_DIR
-- (default backend/uploads/reports), the row only keeps the file name.
CREATE TABLE traffic_reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type varchar(16) NOT NULL
        CHECK (type IN ('accident', 'hazard', 'roadworks', 'police', 'jam', 'other')),
    position geography(Point, 4326) NOT NULL,
    bearing_degrees smallint CHECK (bearing_degrees BETWEEN 0 AND 359),
    text varchar(140),
    photo_file varchar(64),
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL
);

CREATE INDEX traffic_reports_position ON traffic_reports USING gist (position);
CREATE INDEX traffic_reports_expires_at ON traffic_reports (expires_at);
CREATE INDEX traffic_reports_reporter ON traffic_reports (reporter_user_id);

-- "Noch da" / "Weg": one vote per user and report, a later vote replaces the earlier one.
CREATE TABLE traffic_report_votes (
    report_id uuid NOT NULL REFERENCES traffic_reports(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vote varchar(12) NOT NULL CHECK (vote IN ('still_there', 'gone')),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (report_id, user_id)
);

-- Abuse reports about a traffic report reuse user_reports.
ALTER TABLE user_reports
    ADD COLUMN traffic_report_id uuid REFERENCES traffic_reports(id) ON DELETE SET NULL;
