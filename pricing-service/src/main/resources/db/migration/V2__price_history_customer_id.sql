-- Link calculated prices to the customer who owns the order (from order.created) for RBAC on read APIs.

ALTER TABLE price_history ADD COLUMN IF NOT EXISTS customer_id UUID;

CREATE INDEX IF NOT EXISTS idx_price_history_order_id ON price_history(order_id);
