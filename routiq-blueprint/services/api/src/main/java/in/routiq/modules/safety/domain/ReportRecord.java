package in.routiq.modules.safety.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Abuse/safety report submitted by a student against another student or trip.
 */
public record ReportRecord(
    UUID id,
    UUID reporterStudentId,
    UUID subjectStudentId,
    UUID groupId,
    String reason,
    String details,
    String status,
    Instant createdAt
) {
}
