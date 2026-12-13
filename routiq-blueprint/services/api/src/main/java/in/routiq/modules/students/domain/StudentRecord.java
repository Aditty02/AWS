package in.routiq.modules.students.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Core verified student identity and onboarding status.
 */
public record StudentRecord(
    UUID id,
    String firebaseUid,
    String universityEmail,
    String role,
    String status,
    Instant verifiedAt,
    Instant termsAcceptedAt
) {
}
