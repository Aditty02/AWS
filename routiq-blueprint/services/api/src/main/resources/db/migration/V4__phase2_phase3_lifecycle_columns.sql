ALTER TABLE match_proposals
    ADD COLUMN IF NOT EXISTS driver_accepted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS rider_accepted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS detour_seconds INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS walk_meters INTEGER NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX IF NOT EXISTS uq_active_match_proposal_pair
    ON match_proposals (offer_id, request_id)
    WHERE status IN ('PROPOSED', 'ACCEPTED_BY_DRIVER', 'ACCEPTED_BY_RIDERS');

ALTER TABLE ride_group_members
    ADD COLUMN IF NOT EXISTS picked_up_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS dropped_off_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS sharing_enabled BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX IF NOT EXISTS uq_safety_checkin_group_student
    ON safety_checkins (group_id, student_id);
