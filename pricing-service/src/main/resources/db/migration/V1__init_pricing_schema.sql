-- V1__init_pricing_schema.sql

CREATE TABLE tariffs (
    id SERIAL PRIMARY KEY,
    base_fee_minor BIGINT NOT NULL CHECK (base_fee_minor >= 0),
    per_km_fee_minor BIGINT NOT NULL CHECK (per_km_fee_minor >= 0),
    per_kg_fee_minor BIGINT NOT NULL CHECK (per_kg_fee_minor >= 0),
    currency TEXT NOT NULL DEFAULT 'INR',
    effective_from TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE price_history (
    id SERIAL PRIMARY KEY,
    order_id UUID NOT NULL,
    price_minor BIGINT NOT NULL CHECK (price_minor >= 0),
    currency TEXT NOT NULL DEFAULT 'INR',
    calculated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE pricing_outbox (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type TEXT NOT NULL,
    payload JSONB NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    consumed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Index for tariff selection (latest effective_from <= NOW())
CREATE INDEX idx_tariffs_effective_from ON tariffs(effective_from DESC);

-- Index for outbox polling
CREATE INDEX idx_pricing_outbox_published ON pricing_outbox(published) WHERE published = FALSE;

-- Initial Tariff
INSERT INTO tariffs (base_fee_minor, per_km_fee_minor, per_kg_fee_minor, effective_from)
VALUES (5000, 1000, 500, NOW()); -- 50 INR base, 10 INR/km, 5 INR/kg
