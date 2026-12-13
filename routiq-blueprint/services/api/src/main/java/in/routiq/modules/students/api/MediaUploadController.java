package in.routiq.modules.students.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.students.application.MediaUploadService;
import in.routiq.modules.students.domain.MediaUploadIntentRecord;
import in.routiq.modules.students.infrastructure.MediaUploadRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Signed media upload endpoints backed locally or via AWS S3 pre-signed URLs.
 */
@RestController
@RequestMapping("/api/v1/me/uploads")
public class MediaUploadController {

    private final MediaUploadService mediaUploadService;

    public MediaUploadController(MediaUploadService mediaUploadService) {
        this.mediaUploadService = mediaUploadService;
    }

    @PostMapping("/presign")
    @ResponseStatus(HttpStatus.CREATED)
    public MediaUploadIntentRecord presign(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody PresignUploadRequest request
    ) {
        return mediaUploadService.issuePresignedUpload(principal, request.purpose(), request.contentType());
    }

    @PostMapping("/{intentId}/confirm")
    public MediaUploadRepository.IntentRow confirm(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID intentId
    ) {
        return mediaUploadService.confirmUpload(principal, intentId);
    }

    /**
     * Signed upload request payload.
     */
    public record PresignUploadRequest(
        @NotBlank @Size(max = 32) String purpose,
        @NotBlank @Size(max = 128) String contentType
    ) {
    }
}
