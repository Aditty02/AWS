package in.routiq.modules.safety.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Auditable SMS trip pass dispatched to a student's verified emergency contact.
 */
public record SmsTripPassRecord(
    UUID id,
    UUID groupId,
    UUID senderStudentId,
    UUID safetyContactId,
    String recipientName,
    String recipientPhoneE164,
    String passCode,
    String messageBody,
    String provider,
    String providerMessageId,
    String status,
    String errorMessage,
    Instant sentAt,
    Instant expiresAt,
    Instant createdAt
) {
}
