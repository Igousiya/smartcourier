-- V1__init_shipment_schema.sql

-- Courier table (synced from courier.created events)
CREATE TABLE courier (
    id UUID PRIMARY KEY,
    user_id UUID UNIQUE NOT NULL,
    name VARCHAR(255),
    phone VARCHAR(255) UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Shipments table
CREATE TABLE shipment (
    id UUID PRIMARY KEY,
    order_id UUID UNIQUE NOT NULL,
    courier_id UUID REFERENCES courier(id),
    status VARCHAR(50) NOT NULL CHECK (status IN ('CREATED', 'ASSIGNED', 'ACCEPTED', 'PICKED_UP', 'IN_TRANSIT', 'DELIVERED', 'FAILED')),
    assigned_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    version INT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Outbox table for reliable event publishing
CREATE TABLE shipment_outbox (
    event_id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(255) NOT NULL,
    payload JSONB NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Inbox table for idempotent event consumption
CREATE TABLE processed_event (
    event_id UUID PRIMARY KEY,
    consumed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Index for outbox polling
CREATE INDEX idx_shipment_outbox_published ON shipment_outbox(published) WHERE published = FALSE;
