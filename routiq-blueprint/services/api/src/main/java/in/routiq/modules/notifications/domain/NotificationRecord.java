package in.routiq.modules.notifications.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Durable in-app notification persisted in PostgreSQL before any real-time delivery hint.
 */
public record NotificationRecord(
    UUID id,
    UUID recipientStudentId,
    String notificationType,
    String payloadJson,
    Instant readAt,
    Instant createdAt
) {
}
