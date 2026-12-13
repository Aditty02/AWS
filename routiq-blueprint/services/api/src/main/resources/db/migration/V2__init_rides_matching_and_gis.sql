CREATE TABLE pickup_points (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(160) NOT NULL,
    point_geog geography(Point, 4326) NOT NULL,
    verification_state VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED_SYNTHETIC'
        CHECK (verification_state IN ('UNVERIFIED_SYNTHETIC', 'PENDING_FIELD_CHECK', 'VERIFIED', 'DISABLED')),
    source VARCHAR(120) NOT NULL,
    verified_by UUID REFERENCES students(id),
    verified_at TIMESTAMPTZ,
    access_notes TEXT,
    active_hours VARCHAR(120),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_pickup_points_geog ON pickup_points USING GIST (point_geog);

CREATE TABLE geofences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(160) NOT NULL,
    center_geog geography(Point, 4326),
    boundary_geom geometry(Polygon, 4326),
    radius_m INTEGER CHECK (radius_m IS NULL OR radius_m > 0),
    purpose VARCHAR(64) NOT NULL CHECK (purpose IN ('PICKUP', 'DROPOFF', 'CAMPUS_ZONE')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_geofences_center_geog ON geofences USING GIST (center_geog);
CREATE INDEX idx_geofences_boundary_geom ON geofences USING GIST (boundary_geom);

CREATE TABLE route_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider VARCHAR(32) NOT NULL,
    profile VARCHAR(48) NOT NULL,
    route_geom geometry(LineString, 4326) NOT NULL,
    distance_m INTEGER NOT NULL CHECK (distance_m >= 0),
    duration_s INTEGER NOT NULL CHECK (duration_s >= 0),
    fetched_at TIMESTAMPTZ NOT NULL,
    provider_payload_hash VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_route_snapshots_geom ON route_snapshots USING GIST (route_geom);

CREATE TABLE ride_offers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    driver_student_id UUID NOT NULL REFERENCES students(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    origin_geog geography(Point, 4326) NOT NULL,
    destination_geog geography(Point, 4326) NOT NULL,
    origin_label VARCHAR(200) NOT NULL,
    destination_label VARCHAR(200) NOT NULL,
    departure_window TSTZRANGE NOT NULL,
    seats_total SMALLINT NOT NULL CHECK (seats_total BETWEEN 1 AND 8),
    seats_available SMALLINT NOT NULL CHECK (seats_available >= 0 AND seats_available <= seats_total),
    max_detour_seconds INTEGER NOT NULL DEFAULT 600 CHECK (max_detour_seconds >= 0),
    group_preference VARCHAR(32) NOT NULL DEFAULT 'MIXED' CHECK (group_preference IN ('MIXED', 'WOMEN_ONLY', 'MEN_ONLY')),
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'MATCHING', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    route_snapshot_id UUID REFERENCES route_snapshots(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ride_offers_origin_geog ON ride_offers USING GIST (origin_geog);
CREATE INDEX idx_ride_offers_dest_geog ON ride_offers USING GIST (destination_geog);
CREATE INDEX idx_ride_offers_status_window ON ride_offers USING GIST (departure_window) WHERE status = 'PUBLISHED';

CREATE TABLE ride_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rider_student_id UUID NOT NULL REFERENCES students(id),
    origin_geog geography(Point, 4326) NOT NULL,
    destination_geog geography(Point, 4326) NOT NULL,
    origin_label VARCHAR(200) NOT NULL,
    destination_label VARCHAR(200) NOT NULL,
    time_window TSTZRANGE NOT NULL,
    seats_needed SMALLINT NOT NULL DEFAULT 1 CHECK (seats_needed BETWEEN 1 AND 4),
    max_walk_meters INTEGER NOT NULL DEFAULT 600 CHECK (max_walk_meters >= 0),
    preferences JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'MATCHING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ride_requests_origin_geog ON ride_requests USING GIST (origin_geog);
CREATE INDEX idx_ride_requests_status_window ON ride_requests USING GIST (time_window) WHERE status = 'ACTIVE';

CREATE TABLE match_proposals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    offer_id UUID NOT NULL REFERENCES ride_offers(id) ON DELETE CASCADE,
    request_id UUID NOT NULL REFERENCES ride_requests(id) ON DELETE CASCADE,
    pickup_point_id UUID REFERENCES pickup_points(id),
    route_snapshot_id UUID REFERENCES route_snapshots(id),
    score NUMERIC(8, 4) NOT NULL,
    explanation JSONB NOT NULL,
    estimated_cost_cap_inr INTEGER CHECK (estimated_cost_cap_inr IS NULL OR estimated_cost_cap_inr >= 0),
    expires_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PROPOSED'
        CHECK (status IN ('PROPOSED', 'ACCEPTED_BY_DRIVER', 'ACCEPTED_BY_RIDERS', 'CONFIRMED', 'REJECTED', 'EXPIRED', 'WITHDRAWN')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_match_proposals_offer_status ON match_proposals (offer_id, status);
CREATE INDEX idx_match_proposals_request_status ON match_proposals (request_id, status);

CREATE TABLE ride_groups (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    offer_id UUID NOT NULL UNIQUE REFERENCES ride_offers(id),
    route_snapshot_id UUID REFERENCES route_snapshots(id),
    locked_fare_policy JSONB,
    status VARCHAR(32) NOT NULL DEFAULT 'CONFIRMED'
        CHECK (status IN ('CONFIRMED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ride_group_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id UUID NOT NULL REFERENCES ride_groups(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES students(id),
    trip_role VARCHAR(16) NOT NULL CHECK (trip_role IN ('DRIVER', 'RIDER')),
    seats_reserved SMALLINT NOT NULL DEFAULT 1 CHECK (seats_reserved >= 0),
    pickup_point_id UUID REFERENCES pickup_points(id),
    member_status VARCHAR(32) NOT NULL DEFAULT 'REQUESTED'
        CHECK (member_status IN ('REQUESTED', 'ACCEPTED', 'PICKED_UP', 'DROPPED_OFF', 'REJECTED', 'CANCELLED', 'NO_SHOW')),
    consent_accepted_at TIMESTAMPTZ,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_ride_group_member UNIQUE (group_id, student_id)
);

CREATE INDEX idx_ride_group_members_student ON ride_group_members (student_id, member_status);

CREATE TABLE location_pings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id UUID NOT NULL REFERENCES ride_groups(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES students(id),
    point_geog geography(Point, 4326) NOT NULL,
    accuracy_m REAL NOT NULL CHECK (accuracy_m >= 0),
    sequence_number BIGINT NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_location_ping_seq UNIQUE (group_id, student_id, sequence_number)
);

CREATE INDEX idx_location_pings_point_geog ON location_pings USING GIST (point_geog);
CREATE INDEX idx_location_pings_expires_at ON location_pings (expires_at);
CREATE INDEX idx_location_pings_group_recorded ON location_pings (group_id, recorded_at DESC);
