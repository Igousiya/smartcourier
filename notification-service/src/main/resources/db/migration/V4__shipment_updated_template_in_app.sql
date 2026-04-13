-- Shipment updates are surfaced in the customer's notification list / activity feed.
-- (Previously EMAIL-only; many clients only render IN_APP rows.)
UPDATE notification_template
SET channel = 'IN_APP', updated_at = NOW()
WHERE code = 'SHIPMENT_UPDATED';
