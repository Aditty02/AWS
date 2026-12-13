package in.routiq.modules.students.infrastructure.aws;

import in.routiq.config.RoutiqProperties;
import in.routiq.modules.students.domain.ObjectStorageProvider;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Amazon S3 SigV4 pre-signed upload implementation of {@link ObjectStorageProvider}
 * activated when {@code routiq.integrations.storage.provider=aws-s3}.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.storage.provider", havingValue = "aws-s3")
public class AwsS3PresignedStorageProvider implements ObjectStorageProvider {

    private final S3Presigner s3Presigner;
    private final String bucketName;
    private final Clock clock;
    private final boolean ownsPresigner;

    @Autowired
    public AwsS3PresignedStorageProvider(RoutiqProperties properties, Clock clock) {
        String configuredRegion = properties.integrations().storage().region();
        Region region = (configuredRegion == null || configuredRegion.isBlank())
            ? Region.AP_SOUTH_1
            : Region.of(configuredRegion.trim());
        this.s3Presigner = S3Presigner.builder()
            .region(region)
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
        this.bucketName = properties.integrations().storage().bucketName();
        this.clock = clock;
        this.ownsPresigner = true;
    }

    public AwsS3PresignedStorageProvider(S3Presigner s3Presigner, String bucketName, Clock clock) {
        this.s3Presigner = s3Presigner;
        this.bucketName = bucketName;
        this.clock = clock;
        this.ownsPresigner = false;
    }

    @Override
    public String providerName() {
        return "aws-s3";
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

        Duration ttl = Duration.between(Instant.now(clock), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            ttl = Duration.ofMinutes(5);
        }

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
            .bucket(bucketName)
            .key(objectKey)
            .contentType(contentType)
            .build();
        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
            .signatureDuration(ttl)
            .putObjectRequest(putObjectRequest)
            .build();

        PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(presignRequest);
        return new PresignedUpload(
            providerName(),
            objectKey,
            "PUT",
            presigned.url().toExternalForm(),
            Map.of("Content-Type", contentType),
            expiresAt
        );
    }

    @PreDestroy
    public void close() {
        if (ownsPresigner) {
            s3Presigner.close();
        }
    }
}
