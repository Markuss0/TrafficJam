-- Last time the member opened the group chat; drives the unread counter.
ALTER TABLE jam_group_members ADD COLUMN last_read_at timestamptz;
