package in.routiq.modules.admin.application;

import in.routiq.common.DomainException;
import in.routiq.modules.admin.infrastructure.AdminRepository;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.safety.domain.ReportRecord;
import in.routiq.modules.safety.infrastructure.SafetyRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Audited application service for admin moderation and verified pickup-point curation.
 */
@Service
public class AdminService {

    private static final Set<String> ALLOWED_STUDENT_STATUSES = Set.of("ACTIVE", "SUSPENDED", "DEACTIVATED");

    private final StudentAccountService studentAccountService;
    private final SafetyRepository safetyRepository;
    private final AdminRepository adminRepository;
    private final Clock clock;

    public AdminService(
        StudentAccountService studentAccountService,
        SafetyRepository safetyRepository,
        AdminRepository adminRepository,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.safetyRepository = safetyRepository;
        this.adminRepository = adminRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ReportRecord> listReports(AuthenticatedStudent principal) {
        requireAdmin(principal);
        return safetyRepository.findOpenReportsForAdmin();
    }

    @Transactional
    public void updateStudentStatus(
        AuthenticatedStudent principal,
        UUID targetStudentId,
        String newStatus,
        String reason
    ) {
        StudentRecord admin = requireAdmin(principal);
        String normalized = newStatus == null ? "" : newStatus.trim().toUpperCase();
        if (!ALLOWED_STUDENT_STATUSES.contains(normalized)) {
            throw new DomainException("VALIDATION_FAILED", "status must be ACTIVE, SUSPENDED, or DEACTIVATED", HttpStatus.BAD_REQUEST);
        }
        int updated = adminRepository.updateStudentStatus(targetStudentId, normalized);
        if (updated == 0) {
            throw new DomainException("STUDENT_NOT_FOUND", "Target student not found", HttpStatus.NOT_FOUND);
        }
        adminRepository.appendAuditEvent(admin.id(), "STUDENT_STATUS_" + normalized, "STUDENT", targetStudentId, reason.trim());
    }

    @Transactional
    public UUID createVerifiedPickupPoint(
        AuthenticatedStudent principal,
        String name,
        double latitude,
        double longitude,
        String source,
        String accessNotes,
        String activeHours
    ) {
        StudentRecord admin = requireAdmin(principal);
        try {
            new RoutingProvider.GeoPoint(latitude, longitude);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("VALIDATION_FAILED", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
        UUID id = adminRepository.upsertVerifiedPickupPoint(
            name.trim(),
            latitude,
            longitude,
            source.trim(),
            admin.id(),
            Instant.now(clock),
            accessNotes != null ? accessNotes.trim() : null,
            activeHours != null ? activeHours.trim() : null
        );
        adminRepository.appendAuditEvent(admin.id(), "PICKUP_POINT_VERIFIED", "PICKUP_POINT", id, "Verified via admin API: " + source);
        return id;
    }

    private StudentRecord requireAdmin(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (!"ADMIN".equals(student.role())) {
            throw new DomainException("FORBIDDEN", "Admin privileges required", HttpStatus.FORBIDDEN);
        }
        return student;
    }
}
