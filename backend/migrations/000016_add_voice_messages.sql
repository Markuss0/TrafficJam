-- Voice messages: the audio file lives in VOICE_UPLOAD_DIR (default backend/uploads/voice),
-- the row only keeps the file name and the duration.
ALTER TABLE messages
    DROP CONSTRAINT messages_kind_check,
    ADD CONSTRAINT messages_kind_check CHECK (kind IN ('text', 'system', 'voice')),
    ADD COLUMN voice_file varchar(64),
    ADD COLUMN voice_duration_ms integer CHECK (voice_duration_ms BETWEEN 1 AND 60000),
    ADD CONSTRAINT messages_voice_complete CHECK ((kind = 'voice') = (voice_file IS NOT NULL));

ALTER TABLE jam_group_messages
    DROP CONSTRAINT jam_group_messages_kind_check,
    ADD CONSTRAINT jam_group_messages_kind_check CHECK (kind IN ('text', 'system', 'voice')),
    ADD COLUMN voice_file varchar(64),
    ADD COLUMN voice_duration_ms integer CHECK (voice_duration_ms BETWEEN 1 AND 60000),
    ADD CONSTRAINT jam_group_messages_voice_complete CHECK ((kind = 'voice') = (voice_file IS NOT NULL));

CREATE INDEX messages_voice_created ON messages (created_at) WHERE kind = 'voice';
CREATE INDEX jam_group_messages_voice_created ON jam_group_messages (created_at) WHERE kind = 'voice';
