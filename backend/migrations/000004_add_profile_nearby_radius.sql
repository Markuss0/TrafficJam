ALTER TABLE profiles
    ADD COLUMN nearby_radius_meters integer NOT NULL DEFAULT 500,
    ADD CONSTRAINT profiles_nearby_radius_allowed
        CHECK (nearby_radius_meters IN (250, 500, 1000));
