-- Places from OpenStreetMap for drivers: rest areas, service areas, truck parking, fuel stations.
-- Loaded per map tile (0.25° x 0.25°) and kept for 7 days; only these places are stored.
CREATE TABLE poi_tiles (
    tile_key text PRIMARY KEY,
    requested_at timestamptz NOT NULL DEFAULT now(),
    fetched_at timestamptz
);

CREATE TABLE pois (
    id text PRIMARY KEY,
    tile_key text NOT NULL REFERENCES poi_tiles(tile_key) ON DELETE CASCADE,
    kind text NOT NULL CHECK (kind IN ('rest_area', 'services', 'truck_parking', 'fuel')),
    name varchar(120),
    position geography(Point, 4326) NOT NULL
);

CREATE INDEX pois_position ON pois USING gist (position);
CREATE INDEX pois_tile ON pois (tile_key);
