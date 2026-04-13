-- V3__add_price_to_orders.sql

ALTER TABLE orders ADD COLUMN price_minor BIGINT;
ALTER TABLE orders ADD COLUMN currency TEXT DEFAULT 'INR';
