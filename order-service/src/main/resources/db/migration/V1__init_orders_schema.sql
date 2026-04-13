-- V1__init_orders_schema.sql

-- Customers table (synced from user.created events)
CREATE TABLE customers (
    id UUID PRIMARY KEY,
    email TEXT UNIQUE NOT NULL,
    name TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Orders table
CREATE TABLE orders (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customers(id),
    pickup_address TEXT NOT NULL,
    dropoff_address TEXT NOT NULL,
    weight_kg NUMERIC(6,2) NOT NULL CHECK (weight_kg > 0),
    status TEXT NOT NULL CHECK (status IN ('NEW', 'PRICED', 'SHIPPED', 'DELIVERED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Outbox table for reliable event publishing
CREATE TABLE orders_outbox (
    event_id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type TEXT NOT NULL,
    payload JSONB NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Inbox table for idempotent event consumption
CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    consumed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Index for outbox polling
CREATE INDEX idx_orders_outbox_published ON orders_outbox(published) WHERE published = FALSE;
