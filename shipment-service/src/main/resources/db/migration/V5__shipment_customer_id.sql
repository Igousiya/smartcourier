-- Customer who owns the order (from order.confirmed) — used for shipment.updated notifications and tracking.
ALTER TABLE shipment ADD COLUMN IF NOT EXISTS customer_id UUID;
