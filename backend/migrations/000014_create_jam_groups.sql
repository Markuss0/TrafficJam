-- Since when the driver has been slower than 10 km/h (NULL while moving faster).
ALTER TABLE current_driver_locations ADD COLUMN slow_since timestamptz;

CREATE TABLE jam_groups (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name varchar(80) NOT NULL,
    -- Coarse (about 100 m) positions only; exact positions never leave current_driver_locations.
    center geography(Point, 4326) NOT NULL,
    path jsonb NOT NULL DEFAULT '[]',
    member_count integer NOT NULL DEFAULT 0,
    length_meters integer NOT NULL DEFAULT 0,
    average_speed_kmh real NOT NULL DEFAULT 0,
    started_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    below_threshold_since timestamptz,
    dissolved_at timestamptz
);

CREATE INDEX jam_groups_active_center ON jam_groups USING gist (center) WHERE dissolved_at IS NULL;

CREATE TABLE jam_group_members (
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    automatic boolean NOT NULL,
    joined_at timestamptz NOT NULL DEFAULT now(),
    -- Set when the user leaves; they are then never added automatically to this group again.
    left_at timestamptz,
    PRIMARY KEY (group_id, user_id)
);

CREATE INDEX jam_group_members_user ON jam_group_members (user_id);

CREATE TABLE jam_group_messages (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    sender_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    body text NOT NULL CHECK (char_length(body) BETWEEN 1 AND 1000),
    kind varchar(8) NOT NULL DEFAULT 'text' CHECK (kind IN ('text', 'system')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX jam_group_messages_group_created ON jam_group_messages (group_id, created_at DESC, id DESC);
