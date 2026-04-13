-- Seven-digit pickup/dropoff pincodes (validated in API). Backfill legacy rows for migrate safety.
ALTER TABLE orders
    ADD COLUMN pickup_pincode VARCHAR(7) NOT NULL DEFAULT '0000000',
    ADD COLUMN dropoff_pincode VARCHAR(7) NOT NULL DEFAULT '0000000';

ALTER TABLE orders
    ADD CONSTRAINT orders_pickup_pincode_digits CHECK (pickup_pincode ~ '^[0-9]{7}$'),
    ADD CONSTRAINT orders_dropoff_pincode_digits CHECK (dropoff_pincode ~ '^[0-9]{7}$');

ALTER TABLE orders
    ALTER COLUMN pickup_pincode DROP DEFAULT,
    ALTER COLUMN dropoff_pincode DROP DEFAULT;
