CREATE TABLE notification_template (
    id          SERIAL PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(255) NOT NULL,
    channel     VARCHAR(32)  NOT NULL,
    subject_template TEXT,
    body_template    TEXT        NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE notification (
    id            UUID         NOT NULL PRIMARY KEY,
    user_id       UUID         NOT NULL,
    channel       VARCHAR(32)  NOT NULL,
    subject       TEXT,
    body          TEXT         NOT NULL,
    status        VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    template_id   INTEGER REFERENCES notification_template (id),
    error_message TEXT,
    retry_count   INTEGER      NOT NULL DEFAULT 0,
    read_at       TIMESTAMPTZ,
    source_event  VARCHAR(64),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notification_user_created ON notification (user_id, created_at DESC);
CREATE INDEX idx_notification_status ON notification (status);
