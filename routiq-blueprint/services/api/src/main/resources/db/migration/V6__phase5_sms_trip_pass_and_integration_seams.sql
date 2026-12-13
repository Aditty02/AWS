-- Phase 5: No-smartphone SMS trip pass, verified safety contacts, safe-arrival escalation, and AWS-ready upload seams

ALTER TABLE safety_contacts
    ADD COLUMN IF NOT EXISTS verification_code_hash VARCHAR(128),
    ADD COLUMN IF NOT EXISTS verification_expires_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS verification_attempts INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_verification_sent_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_safety_contacts_student
    ON safety_contacts (student_id, created_at DESC);

ALTER TABLE safety_checkins
    ADD COLUMN IF NOT EXISTS escalation_sms_sent_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_safety_checkins_pending_prompt
    ON safety_checkins (outcome, prompted_at)
    WHERE outcome = 'PENDING';

CREATE TABLE IF NOT EXISTS sms_trip_passes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id UUID NOT NULL REFERENCES ride_groups(id) ON DELETE CASCADE,
    sender_student_id UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    safety_contact_id UUID REFERENCES safety_contacts(id) ON DELETE SET NULL,
    recipient_name VARCHAR(120) NOT NULL,
    recipient_phone_e164 VARCHAR(24) NOT NULL,
    pass_code VARCHAR(16) NOT NULL,
    message_body TEXT NOT NULL,
    provider VARCHAR(32) NOT NULL,
    provider_message_id VARCHAR(128),
    status VARCHAR(32) NOT NULL CHECK (status IN ('QUEUED', 'SENT', 'DELIVERED', 'FAILED')),
    error_message TEXT,
    sent_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_sms_trip_passes_group_sender
    ON sms_trip_passes (group_id, sender_student_id, created_at DESC);

CREATE TABLE IF NOT EXISTS media_upload_intents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    student_id UUID NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    purpose VARCHAR(32) NOT NULL CHECK (purpose IN ('PROFILE_AVATAR', 'VEHICLE_DOC')),
    object_key VARCHAR(256) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    provider VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('ISSUED', 'CONFIRMED', 'EXPIRED')),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_media_upload_intents_student
    ON media_upload_intents (student_id, created_at DESC);
