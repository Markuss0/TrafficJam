-- A jam report can open a jam group: the report keeps it alive until it runs out, the direction of
-- the report decides who is invited, created_by limits how many groups a driver can open.
ALTER TABLE jam_groups
    ADD COLUMN source_report_id uuid REFERENCES traffic_reports(id) ON DELETE SET NULL,
    ADD COLUMN bearing_degrees real,
    ADD COLUMN created_by uuid REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX jam_groups_created_by ON jam_groups (created_by, started_at) WHERE created_by IS NOT NULL;
