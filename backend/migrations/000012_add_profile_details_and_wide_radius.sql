ALTER TABLE profiles
    ADD COLUMN car varchar(40),
    ADD COLUMN plate_district varchar(3),
    ADD COLUMN status_text varchar(80),
    ADD COLUMN chat_requests_enabled boolean NOT NULL DEFAULT true,
    ADD CONSTRAINT profiles_plate_district_format
        CHECK (plate_district IS NULL OR plate_district ~ '^[A-ZÄÖÜ]{1,3}$'),
    DROP CONSTRAINT profiles_nearby_radius_allowed,
    ADD CONSTRAINT profiles_nearby_radius_allowed
        CHECK (nearby_radius_meters BETWEEN 250 AND 50000);
