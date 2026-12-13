package in.routiq.modules.safety.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Verified or unverified emergency contact owned by a student.
 */
public record SafetyContactRecord(
    UUID id,
    UUID studentId,
    String contactName,
    String contactPhoneE164,
    Instant verifiedAt,
    boolean smsConsentGranted,
    Instant createdAt
) {
}
