-- Align order pincodes with Indian PIN format: exactly 6 digits, first digit 1–9.
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_pickup_pincode_digits;
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_dropoff_pincode_digits;

-- Normalize legacy 7-digit values to a valid 6-digit PIN (truncate from the left is unsafe; use first 6 chars).
UPDATE orders
SET pickup_pincode = left(regexp_replace(pickup_pincode, '[^0-9]', '', 'g'), 6)
WHERE length(regexp_replace(pickup_pincode, '[^0-9]', '', 'g')) >= 6;

UPDATE orders
SET dropoff_pincode = left(regexp_replace(dropoff_pincode, '[^0-9]', '', 'g'), 6)
WHERE length(regexp_replace(dropoff_pincode, '[^0-9]', '', 'g')) >= 6;

-- Rows that still do not match Indian PIN (e.g. too short) get a deterministic placeholder.
UPDATE orders
SET pickup_pincode = '110001'
WHERE pickup_pincode !~ '^[1-9][0-9]{5}$';

UPDATE orders
SET dropoff_pincode = '560001'
WHERE dropoff_pincode !~ '^[1-9][0-9]{5}$';

ALTER TABLE orders
    ALTER COLUMN pickup_pincode TYPE VARCHAR(6),
    ALTER COLUMN dropoff_pincode TYPE VARCHAR(6);

ALTER TABLE orders
    ADD CONSTRAINT orders_pickup_pincode_in CHECK (pickup_pincode ~ '^[1-9][0-9]{5}$'),
    ADD CONSTRAINT orders_dropoff_pincode_in CHECK (dropoff_pincode ~ '^[1-9][0-9]{5}$');
