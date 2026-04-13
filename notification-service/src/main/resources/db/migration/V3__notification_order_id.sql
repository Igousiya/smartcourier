ALTER TABLE notification
    ADD COLUMN order_id UUID;

CREATE INDEX idx_notification_user_order ON notification (user_id, order_id)
    WHERE order_id IS NOT NULL;
