CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE allowed_email_domains (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    domain VARCHAR(255) NOT NULL UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE students (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    firebase_uid VARCHAR(128) NOT NULL UNIQUE,
    university_email VARCHAR(320) NOT NULL UNIQUE,
    role VARCHAR(32) NOT NULL DEFAULT 'STUDENT' CHECK (role IN ('STUDENT', 'ADMIN')),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED')),
    verified_at TIMESTAMPTZ NOT NULL,
    terms_accepted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE student_profiles (
    student_id UUID PRIMARY KEY REFERENCES students(id) ON DELETE CASCADE,
    display_name VARCHAR(120) NOT NULL,
    avatar_ref VARCHAR(512),
    gender_optional VARCHAR(32),
    group_preference VARCHAR(32) NOT NULL DEFAULT 'MIXED' CHECK (group_preference IN ('MIXED', 'WOMEN_ONLY', 'MEN_ONLY')),
    privacy_flags JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE vehicles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_student_id UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    vehicle_type VARCHAR(32) NOT NULL CHECK (vehicle_type IN ('CAR', 'TWO_WHEELER')),
    make_model VARCHAR(120),
    color VARCHAR(40) NOT NULL,
    registration_last4 VARCHAR(16),
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED' CHECK (verification_status IN ('UNVERIFIED', 'PENDING', 'VERIFIED', 'REJECTED')),
    seat_capacity SMALLINT NOT NULL CHECK (seat_capacity BETWEEN 1 AND 8),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_vehicles_owner_active ON vehicles (owner_student_id, active);
