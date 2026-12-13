package in.routiq.modules.students.application;

import in.routiq.common.DomainException;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.students.domain.MediaUploadIntentRecord;
import in.routiq.modules.students.domain.ObjectStorageProvider;
import in.routiq.modules.students.domain.StudentRecord;
import in.routiq.modules.students.infrastructure.MediaUploadRepository;
import in.routiq.modules.students.infrastructure.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues AWS S3-ready signed upload intents for profile avatars and vehicle documents.
 */
@Service
public class MediaUploadService {

    private static final Set<String> ALLOWED_PURPOSES = Set.of("PROFILE_AVATAR", "VEHICLE_DOC");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
        "image/jpeg",
        "image/png",
        "image/webp",
        "application/pdf"
    );

    private final StudentAccountService studentAccountService;
    private final StudentRepository studentRepository;
    private final MediaUploadRepository mediaUploadRepository;
    private final ObjectStorageProvider objectStorageProvider;
    private final RoutiqProperties properties;
    private final Clock clock;

    public MediaUploadService(
        StudentAccountService studentAccountService,
        StudentRepository studentRepository,
        MediaUploadRepository mediaUploadRepository,
        ObjectStorageProvider objectStorageProvider,
        RoutiqProperties properties,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.studentRepository = studentRepository;
        this.mediaUploadRepository = mediaUploadRepository;
        this.objectStorageProvider = objectStorageProvider;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public MediaUploadIntentRecord issuePresignedUpload(
        AuthenticatedStudent principal,
        String purpose,
        String contentType
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        String normalizedPurpose = purpose == null ? "" : purpose.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PURPOSES.contains(normalizedPurpose)) {
            throw new DomainException(
                "VALIDATION_FAILED",
                "purpose must be PROFILE_AVATAR or VEHICLE_DOC",
                HttpStatus.BAD_REQUEST
            );
        }
        String normalizedType = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(normalizedType)) {
            throw new DomainException(
                "VALIDATION_FAILED",
                "Unsupported contentType; allowed: image/jpeg, image/png, image/webp, application/pdf",
                HttpStatus.BAD_REQUEST
            );
        }
        if ("PROFILE_AVATAR".equals(normalizedPurpose) && "application/pdf".equals(normalizedType)) {
            throw new DomainException(
                "VALIDATION_FAILED",
                "Profile avatar must be an image (jpeg, png, or webp)",
                HttpStatus.BAD_REQUEST
            );
        }

        Instant expiresAt = Instant.now(clock).plus(
            properties.integrations().storage().presignExpiryMinutes(),
            ChronoUnit.MINUTES
        );
        var presigned = objectStorageProvider.issuePresignedUpload(
            student.id(),
            normalizedPurpose,
            normalizedType,
            expiresAt
        );
        var row = mediaUploadRepository.create(
            student.id(),
            normalizedPurpose,
            presigned.objectKey(),
            normalizedType,
            presigned.provider(),
            expiresAt
        );
        return new MediaUploadIntentRecord(
            row.id(),
            row.studentId(),
            row.purpose(),
            row.objectKey(),
            row.contentType(),
            row.provider(),
            presigned.uploadMethod(),
            presigned.uploadUrl(),
            presigned.requiredHeaders(),
            row.status(),
            row.expiresAt(),
            row.createdAt()
        );
    }

    @Transactional
    public MediaUploadRepository.IntentRow confirmUpload(AuthenticatedStudent principal, UUID intentId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        var confirmed = mediaUploadRepository.confirmForStudent(intentId, student.id())
            .orElseThrow(() -> new DomainException(
                "UPLOAD_INTENT_NOT_FOUND",
                "Upload intent not found or expired",
                HttpStatus.NOT_FOUND
            ));
        if ("PROFILE_AVATAR".equals(confirmed.purpose())) {
            studentRepository.updateProfile(student.id(), null, confirmed.objectKey(), null);
        }
        return confirmed;
    }
}
