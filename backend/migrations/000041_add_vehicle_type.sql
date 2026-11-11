-- Car, truck or motorcycle; existing accounts become cars.
ALTER TABLE profiles
    ADD COLUMN vehicle_type varchar(12) NOT NULL DEFAULT 'car'
    CHECK (vehicle_type IN ('car', 'truck', 'motorcycle'));
