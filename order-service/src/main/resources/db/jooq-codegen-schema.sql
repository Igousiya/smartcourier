-- Schema-only DDL for jOOQ codegen (embedded H2 via DDLDatabase).
-- Flyway migrations under db/migration remain the source of truth at runtime on PostgreSQL.

CREATE TABLE customers (
    id UUID PRIMARY KEY,
    email VARCHAR(4000) NOT NULL UNIQUE,
    name VARCHAR(4000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE orders (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL,
    pickup_address VARCHAR(4000) NOT NULL,
    pickup_pincode VARCHAR(6) NOT NULL,
    dropoff_address VARCHAR(4000) NOT NULL,
    dropoff_pincode VARCHAR(6) NOT NULL,
    weight_kg DECIMAL(6,2) NOT NULL,
    status VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    price_minor BIGINT,
    currency VARCHAR(16) DEFAULT 'INR',
    version INTEGER NOT NULL DEFAULT 1,
    sender_name VARCHAR(255) NOT NULL,
    sender_phone VARCHAR(32) NOT NULL,
    receiver_name VARCHAR(255) NOT NULL,
    receiver_phone VARCHAR(32) NOT NULL,
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers (id)
);

CREATE TABLE orders_outbox (
    event_id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(255) NOT NULL,
    payload CLOB NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE processed_events (
    event_id UUID PRIMARY KEY,
    consumed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE user_created_inbox (
    event_id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    email VARCHAR(4000) NOT NULL,
    full_name VARCHAR(4000),
    received_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    consumed_at TIMESTAMP WITH TIME ZONE
);
