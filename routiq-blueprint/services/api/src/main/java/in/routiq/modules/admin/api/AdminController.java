package in.routiq.modules.admin.api;

import in.routiq.modules.admin.application.AdminService;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.safety.domain.ReportRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Restricted, audited admin moderation and pickup-point management endpoints.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/reports")
    public List<ReportRecord> listReports(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return adminService.listReports(principal);
    }

    @PatchMapping("/students/{studentId}/status")
    public void updateStudentStatus(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID studentId,
        @Valid @RequestBody UpdateStatusRequest request
    ) {
        adminService.updateStudentStatus(principal, studentId, request.status(), request.reason());
    }

    @PostMapping("/pickup-points")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, UUID> addVerifiedPickupPoint(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody CreateVerifiedPickupPointRequest request
    ) {
        UUID id = adminService.createVerifiedPickupPoint(
            principal,
            request.name(),
            request.latitude(),
            request.longitude(),
            request.source(),
            request.accessNotes(),
            request.activeHours()
        );
        return Map.of("id", id);
    }

    /**
     * Request payload to update a student's moderation status with a required audit reason.
     */
    public record UpdateStatusRequest(
        @NotBlank String status,
        @NotBlank @Size(max = 500) String reason
    ) {
    }

    /**
     * Request payload to record a field-verified campus pickup point.
     */
    public record CreateVerifiedPickupPointRequest(
        @NotBlank @Size(max = 160) String name,
        double latitude,
        double longitude,
        @NotBlank @Size(max = 120) String source,
        @Size(max = 1000) String accessNotes,
        @Size(max = 120) String activeHours
    ) {
    }
}
