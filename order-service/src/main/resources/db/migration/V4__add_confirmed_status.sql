-- V4__add_confirmed_status.sql

ALTER TABLE orders DROP CONSTRAINT orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check
  CHECK (status IN ('NEW', 'PRICED', 'CONFIRMED', 'SHIPPED', 'DELIVERED'));
