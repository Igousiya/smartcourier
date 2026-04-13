-- V4__seed_initial_data.sql — dev seed users (passwords documented in repo README).

-- 1. ADMIN
INSERT INTO users (id, email, password_hash, full_name, enabled, created_at)
VALUES (
    'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11',
    'admin@seed.smartcourier.sc',
    '$2a$10$43s/TmcB4.nkaOFvLDrCPuuHDF36mU9.qk7jyWBUT01CjRw4W3mA.',
    'Admin User',
    TRUE,
    NOW()
);

INSERT INTO user_roles (user_id, role_id)
VALUES ('a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11', (SELECT id FROM roles WHERE code = 'ADMIN'));

-- 2. COURIER 1
INSERT INTO users (id, email, password_hash, full_name, phone, enabled, created_at)
VALUES (
    'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a12',
    'courier1@seed.smartcourier.sc',
    '$2a$10$43s/TmcB4.nkaOFvLDrCPuuHDF36mU9.qk7jyWBUT01CjRw4W3mA.',
    'Courier One',
    '+919876543210',
    TRUE,
    NOW()
);

INSERT INTO user_roles (user_id, role_id)
VALUES ('a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a12', (SELECT id FROM roles WHERE code = 'COURIER'));

INSERT INTO outbox (id, event_type, payload, created_at, published)
VALUES (
    gen_random_uuid(),
    'user.created',
    jsonb_build_object(
        'version', 'v1',
        'eventId', gen_random_uuid(),
        'eventType', 'user.created',
        'occurredAt', extract(epoch from now()),
        'userId', 'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a12',
        'email', 'courier1@seed.smartcourier.sc',
        'fullName', 'Courier One',
        'phone', '+919876543210',
        'roles', jsonb_build_array('COURIER')
    ),
    NOW(),
    FALSE
);

-- 3. COURIER 2
INSERT INTO users (id, email, password_hash, full_name, phone, enabled, created_at)
VALUES (
    'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a13',
    'courier2@seed.smartcourier.sc',
    '$2a$10$43s/TmcB4.nkaOFvLDrCPuuHDF36mU9.qk7jyWBUT01CjRw4W3mA.',
    'Courier Two',
    '+919876543211',
    TRUE,
    NOW()
);

INSERT INTO user_roles (user_id, role_id)
VALUES ('a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a13', (SELECT id FROM roles WHERE code = 'COURIER'));

INSERT INTO outbox (id, event_type, payload, created_at, published)
VALUES (
    gen_random_uuid(),
    'user.created',
    jsonb_build_object(
        'version', 'v1',
        'eventId', gen_random_uuid(),
        'eventType', 'user.created',
        'occurredAt', extract(epoch from now()),
        'userId', 'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a13',
        'email', 'courier2@seed.smartcourier.sc',
        'fullName', 'Courier Two',
        'phone', '+919876543211',
        'roles', jsonb_build_array('COURIER')
    ),
    NOW(),
    FALSE
);
