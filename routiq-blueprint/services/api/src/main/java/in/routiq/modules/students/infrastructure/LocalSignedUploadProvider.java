package in.routiq.modules.students.infrastructure;

import in.routiq.modules.students.domain.ObjectStorageProvider;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Local development storage adapter returning deterministic scoped object keys
 * that mirror Amazon S3 pre-signed PUT contracts.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalSignedUploadProvider implements ObjectStorageProvider {

    @Override
    public String providerName() {
        return "local";
    }

    @Override
    public PresignedUpload issuePresignedUpload(
        UUID studentId,
        String purpose,
        String contentType,
        Instant expiresAt
    ) {
        String extension = switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            case "application/pdf" -> "pdf";
            default -> "jpg";
        };
        String folder = "VEHICLE_DOC".equals(purpose) ? "vehicle-docs" : "avatars";
        String objectKey = "students/" + studentId + "/" + folder + "/" + UUID.randomUUID() + "." + extension;
        String localUrl = "/local-storage-stub/" + objectKey;
        return new PresignedUpload(
            providerName(),
            objectKey,
            "PUT",
            localUrl,
            Map.of("Content-Type", contentType),
            expiresAt
        );
    }
}
