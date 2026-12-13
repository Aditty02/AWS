package in.routiq.modules.safety.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Safe-arrival check-in record created after trip completion.
 */
public record SafetyCheckinRecord(
    UUID id,
    UUID groupId,
    UUID studentId,
    Instant promptedAt,
    Instant responseAt,
    String outcome,
    Instant escalationSmsSentAt
) {
}
