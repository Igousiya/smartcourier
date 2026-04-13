-- Inbox table for user.created events.
-- Kafka consumer writes into this table; a scheduled processor consumes it and upserts customers.
CREATE TABLE IF NOT EXISTS user_created_inbox (
    event_id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    email TEXT NOT NULL,
    full_name TEXT,
    received_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    consumed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_user_created_inbox_unconsumed
    ON user_created_inbox(consumed_at)
    WHERE consumed_at IS NULL;

