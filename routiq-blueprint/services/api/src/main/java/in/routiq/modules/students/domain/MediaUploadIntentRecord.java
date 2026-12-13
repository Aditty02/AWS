package in.routiq.modules.students.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Persisted signed upload intent linking student media uploads to Amazon S3 or local stub.
 */
public record MediaUploadIntentRecord(
    UUID id,
    UUID studentId,
    String purpose,
    String objectKey,
    String contentType,
    String provider,
    String uploadMethod,
    String uploadUrl,
    Map<String, String> requiredHeaders,
    String status,
    Instant expiresAt,
    Instant createdAt
) {
}
