package in.routiq.modules.students.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Signed object storage port for student avatars and vehicle document verification.
 *
 * <p>Ready to plug in Amazon S3 pre-signed PUT URLs after Phase 5 without editing API contracts.
 */
public interface ObjectStorageProvider {

    String providerName();

    PresignedUpload issuePresignedUpload(
        UUID studentId,
        String purpose,
        String contentType,
        Instant expiresAt
    );

    /**
     * Presigned client upload contract.
     */
    record PresignedUpload(
        String provider,
        String objectKey,
        String uploadMethod,
        String uploadUrl,
        Map<String, String> requiredHeaders,
        Instant expiresAt
    ) {
    }
}
