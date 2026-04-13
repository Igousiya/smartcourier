-- Seed the two couriers aligned with auth-service dev seed users (V4__seed_initial_data.sql).
-- Those user.created Kafka events were consumed by shipment-service before the raw-SQL
-- fix was in place (old code threw BadSqlGrammarException), so the courier rows were
-- never written. This migration backfills them directly.
INSERT INTO courier (id, user_id, name, phone, created_at)
VALUES
    (gen_random_uuid(), 'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a12', 'Courier One', '+919876543210', NOW()),
    (gen_random_uuid(), 'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a13', 'Courier Two', '+919876543211', NOW())
ON CONFLICT (user_id) DO NOTHING;
