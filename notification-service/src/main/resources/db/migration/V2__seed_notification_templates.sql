INSERT INTO notification_template (code, name, channel, subject_template, body_template)
SELECT 'ORDER_CONFIRMED', 'Order confirmed', 'EMAIL', 'Order {{orderId}} confirmed',
       'Your order {{orderId}} has been confirmed. Thank you for using SmartCourier.'
WHERE NOT EXISTS (SELECT 1 FROM notification_template WHERE code = 'ORDER_CONFIRMED');

INSERT INTO notification_template (code, name, channel, subject_template, body_template)
SELECT 'PRICING_CALCULATED', 'Price ready', 'EMAIL', 'Price calculated for order {{orderId}}',
       'Pricing is ready for order {{orderId}}. Amount: {{price}}.'
WHERE NOT EXISTS (SELECT 1 FROM notification_template WHERE code = 'PRICING_CALCULATED');

INSERT INTO notification_template (code, name, channel, subject_template, body_template)
SELECT 'SHIPMENT_UPDATED', 'Shipment update', 'EMAIL', 'Shipment {{shipmentId}}: {{status}}',
       'Your shipment {{shipmentId}} for order {{orderId}} is now {{status}}.'
WHERE NOT EXISTS (SELECT 1 FROM notification_template WHERE code = 'SHIPMENT_UPDATED');
