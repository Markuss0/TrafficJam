-- Estimates for jam groups: lanes of the road (from OpenStreetMap, null = unknown) and the length
-- some minutes ago for the trend (growing / shrinking).
ALTER TABLE jam_groups
    ADD COLUMN lanes smallint,
    ADD COLUMN lanes_checked_at timestamptz,
    ADD COLUMN trend_length_meters integer,
    ADD COLUMN trend_at timestamptz;
