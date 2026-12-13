-- Deterministic spatial boundary test fixtures (non-production).
-- Used to validate ST_DWithin radius thresholds, one-way/detour test cases, and cleanup behavior.

INSERT INTO pickup_points (id, name, point_geog, verification_state, source, access_notes, enabled)
VALUES
    (
        'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1',
        'Fixture Origin Center',
        ST_SetSRID(ST_MakePoint(85.820000, 20.350000), 4326)::geography,
        'UNVERIFIED_SYNTHETIC',
        'gis_test_fixture',
        'Reference point for ST_DWithin boundary assertions',
        TRUE
    ),
    (
        'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2',
        'Fixture Point ~450m East',
        ST_SetSRID(ST_MakePoint(85.824300, 20.350000), 4326)::geography,
        'UNVERIFIED_SYNTHETIC',
        'gis_test_fixture',
        'Inside 500m radius filter, verify exact metre computation via PostGIS',
        TRUE
    ),
    (
        'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa3',
        'Fixture Point ~900m East',
        ST_SetSRID(ST_MakePoint(85.828600, 20.350000), 4326)::geography,
        'UNVERIFIED_SYNTHETIC',
        'gis_test_fixture',
        'Outside 500m radius filter',
        TRUE
    )
ON CONFLICT (id) DO NOTHING;
