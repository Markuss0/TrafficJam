-- Road and place names from OpenStreetMap (instead of the phone's geocoder).
ALTER TABLE jam_groups
    ADD COLUMN road varchar(60),
    ADD COLUMN place_name varchar(80);

-- Road at a driver's position (cells of about 100 m), for the "Trucker <road>" radio channel.
CREATE TABLE road_names (
    cell_key text PRIMARY KEY,
    road varchar(60),
    fetched_at timestamptz NOT NULL DEFAULT now()
);
