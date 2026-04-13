-- Align DB constraint with ShipmentStatus.CANCELLED (used by cancel flow).

ALTER TABLE shipment DROP CONSTRAINT IF EXISTS shipment_status_check;
ALTER TABLE shipment ADD CONSTRAINT shipment_status_check
  CHECK (status IN (
    'CREATED', 'ASSIGNED', 'ACCEPTED', 'PICKED_UP', 'IN_TRANSIT',
    'DELIVERED', 'FAILED', 'CANCELLED'
  ));
