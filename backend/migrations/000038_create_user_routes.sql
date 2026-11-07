-- "Meine Strecken": start and destination rounded to about 100 m, optional days and time window.
-- Days are a bit mask, Monday = 1 ... Sunday = 64. The time window uses the driver's time zone.
CREATE TABLE user_routes (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name varchar(40) NOT NULL,
    start_point geography(Point, 4326) NOT NULL,
    end_point geography(Point, 4326) NOT NULL,
    days smallint CHECK (days BETWEEN 1 AND 127),
    from_minute smallint CHECK (from_minute BETWEEN 0 AND 1439),
    to_minute smallint CHECK (to_minute BETWEEN 0 AND 1439),
    time_zone varchar(64) NOT NULL DEFAULT 'UTC',
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX user_routes_user ON user_routes (user_id);

-- A driver hears about one jam on one route only once.
CREATE TABLE route_jam_alerts (
    route_id uuid NOT NULL REFERENCES user_routes(id) ON DELETE CASCADE,
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (route_id, group_id)
);
