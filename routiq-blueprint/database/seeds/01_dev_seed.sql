-- Non-production development seed data.
-- IMPORTANT: All coordinates below are synthetic placeholders and explicitly marked UNVERIFIED_SYNTHETIC.
-- Field-verified campus coordinates must be added by an admin after physical verification.

INSERT INTO allowed_email_domains (domain, active, notes)
VALUES ('example.edu', TRUE, 'Synthetic local development domain; configure official KIIT domains via env/admin')
ON CONFLICT (domain) DO NOTHING;

INSERT INTO students (id, firebase_uid, university_email, role, status, verified_at, terms_accepted_at)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'dev-uid-driver-1', 'driver1@example.edu', 'STUDENT', 'ACTIVE', now(), now()),
    ('11111111-1111-1111-1111-111111111102', 'dev-uid-rider-1', 'rider1@example.edu', 'STUDENT', 'ACTIVE', now(), now()),
    ('11111111-1111-1111-1111-111111111103', 'dev-uid-rider-2', 'rider2@example.edu', 'STUDENT', 'ACTIVE', now(), now())
ON CONFLICT (firebase_uid) DO NOTHING;

INSERT INTO student_profiles (student_id, display_name, group_preference)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'Aarav (Synthetic Driver)', 'MIXED'),
    ('11111111-1111-1111-1111-111111111102', 'Diya (Synthetic Rider)', 'MIXED'),
    ('11111111-1111-1111-1111-111111111103', 'Kabir (Synthetic Rider)', 'MIXED')
ON CONFLICT (student_id) DO NOTHING;

INSERT INTO vehicles (id, owner_student_id, vehicle_type, make_model, color, registration_last4, verification_status, seat_capacity, active)
VALUES
    ('22222222-2222-2222-2222-222222222201', '11111111-1111-1111-1111-111111111101', 'CAR', 'Synthetic Hatchback', 'Silver', '0101', 'UNVERIFIED', 3, TRUE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO pickup_points (id, name, point_geog, verification_state, source, access_notes, active_hours, enabled)
VALUES
    (
        '33333333-3333-3333-3333-333333333301',
        'Synthetic Campus North Point (Placeholder)',
        ST_SetSRID(ST_MakePoint(85.8189, 20.3555), 4326)::geography,
        'UNVERIFIED_SYNTHETIC',
        'synthetic_dev_seed',
        'Placeholder coordinate for local development only; verify on foot before field use.',
        '06:00-22:00',
        TRUE
    ),
    (
        '33333333-3333-3333-3333-333333333302',
        'Synthetic Transit Hub Point (Placeholder)',
        ST_SetSRID(ST_MakePoint(85.8435, 20.2682), 4326)::geography,
        'UNVERIFIED_SYNTHETIC',
        'synthetic_dev_seed',
        'Placeholder coordinate for local development only; verify on foot before field use.',
        '06:00-22:00',
        TRUE
    )
ON CONFLICT (id) DO NOTHING;

INSERT INTO ride_offers (
    id, driver_student_id, vehicle_id, origin_geog, destination_geog,
    origin_label, destination_label, departure_window, seats_total, seats_available, status
)
VALUES (
    '44444444-4444-4444-4444-444444444401',
    '11111111-1111-1111-1111-111111111101',
    '22222222-2222-2222-2222-222222222201',
    ST_SetSRID(ST_MakePoint(85.8189, 20.3555), 4326)::geography,
    ST_SetSRID(ST_MakePoint(85.8435, 20.2682), 4326)::geography,
    'Synthetic Campus North Point',
    'Synthetic Transit Hub Point',
    tstzrange(now() + interval '1 hour', now() + interval '1 hour 20 minutes', '[]'),
    3,
    3,
    'PUBLISHED'
)
ON CONFLICT (id) DO NOTHING;
