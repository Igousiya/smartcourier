CREATE TABLE shipment_assignment_attempt (
    shipment_id UUID NOT NULL,
    courier_id UUID NOT NULL,
    attempted_at TIMESTAMPTZ DEFAULT NOW(),
    PRIMARY KEY (shipment_id, courier_id)
);
