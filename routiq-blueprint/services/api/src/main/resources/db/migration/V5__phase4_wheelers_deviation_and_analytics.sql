-- Phase 4 & wheeler-type refinements

ALTER TABLE vehicles
    DROP CONSTRAINT IF EXISTS vehicles_vehicle_type_check;

ALTER TABLE vehicles
    ADD COLUMN IF NOT EXISTS wheeler_count SMALLINT NOT NULL DEFAULT 4
        CHECK (wheeler_count BETWEEN 2 AND 8);

UPDATE vehicles
SET wheeler_count = CASE
    WHEN vehicle_type = 'TWO_WHEELER' THEN 2
    WHEN vehicle_type = 'THREE_WHEELER' THEN 3
    ELSE 4
END;

ALTER TABLE vehicles
    ADD CONSTRAINT vehicles_vehicle_type_check
        CHECK (vehicle_type IN ('TWO_WHEELER', 'THREE_WHEELER', 'FOUR_WHEELER', 'CAR', 'OTHER'));

ALTER TABLE student_profiles
    ADD COLUMN IF NOT EXISTS preferred_wheeler_count SMALLINT
        CHECK (preferred_wheeler_count IS NULL OR preferred_wheeler_count BETWEEN 2 AND 8);

ALTER TABLE ride_requests
    ADD COLUMN IF NOT EXISTS preferred_wheeler_count SMALLINT
        CHECK (preferred_wheeler_count IS NULL OR preferred_wheeler_count BETWEEN 2 AND 8);

ALTER TABLE ride_groups
    ADD COLUMN IF NOT EXISTS off_route_consecutive_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS deviation_alert_active BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS deviation_dismissed_at TIMESTAMPTZ;
