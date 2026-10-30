-- System messages (game results, jam group notices) get a code and arguments, so each app shows
-- them in its own language. `body` keeps the German text for older apps.
ALTER TABLE messages
    ADD COLUMN system_code varchar(32),
    ADD COLUMN system_args jsonb;

ALTER TABLE jam_group_messages
    ADD COLUMN system_code varchar(32),
    ADD COLUMN system_args jsonb;
