CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE current_driver_locations (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    position geography(Point, 4326) NOT NULL,
    accuracy_meters real NOT NULL CHECK (accuracy_meters >= 0 AND accuracy_meters <= 50),
    speed_meters_per_second real CHECK (speed_meters_per_second >= 0),
    bearing_degrees real CHECK (bearing_degrees >= 0 AND bearing_degrees < 360),
    motion_state varchar(16) NOT NULL CHECK (motion_state IN ('stationary', 'driving')),
    measured_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX current_driver_locations_position_index
    ON current_driver_locations USING gist (position);

CREATE INDEX current_driver_locations_updated_at_index
    ON current_driver_locations (updated_at);
