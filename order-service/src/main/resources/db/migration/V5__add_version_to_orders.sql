-- V5__add_version_to_orders.sql

ALTER TABLE orders ADD COLUMN version INT NOT NULL DEFAULT 1;
