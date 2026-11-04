-- Stadt-Land-Fluss in a jam group: one open round per group, one set of answers per member.
CREATE TABLE jam_slf_rounds (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id uuid NOT NULL REFERENCES jam_groups(id) ON DELETE CASCADE,
    letter char(1) NOT NULL,
    ends_at timestamptz NOT NULL,
    finished_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX jam_slf_rounds_one_open ON jam_slf_rounds (group_id) WHERE finished_at IS NULL;
CREATE INDEX jam_slf_rounds_group_created ON jam_slf_rounds (group_id, created_at DESC);

CREATE TABLE jam_slf_answers (
    round_id uuid NOT NULL REFERENCES jam_slf_rounds(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    answers jsonb NOT NULL,
    points integer,
    PRIMARY KEY (round_id, user_id)
);
