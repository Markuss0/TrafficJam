CREATE TABLE message_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    recipient_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status varchar(16) NOT NULL DEFAULT 'pending'
        CHECK (status IN ('pending', 'accepted', 'rejected', 'cancelled')),
    created_at timestamptz NOT NULL DEFAULT now(),
    responded_at timestamptz,
    CHECK (sender_user_id <> recipient_user_id)
);

CREATE UNIQUE INDEX message_requests_one_pending_pair
    ON message_requests (
        LEAST(sender_user_id, recipient_user_id),
        GREATEST(sender_user_id, recipient_user_id)
    )
    WHERE status = 'pending';

CREATE INDEX message_requests_recipient_status_created
    ON message_requests (recipient_user_id, status, created_at DESC);
