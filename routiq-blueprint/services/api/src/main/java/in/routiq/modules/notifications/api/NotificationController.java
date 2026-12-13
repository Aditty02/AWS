package in.routiq.modules.notifications.api;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.notifications.domain.NotificationRecord;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Durable notification inbox endpoints for the authenticated student.
 */
@RestController
@RequestMapping("/api/v1/me/notifications")
public class NotificationController {

    private final StudentAccountService studentAccountService;
    private final NotificationRepository notificationRepository;

    public NotificationController(
        StudentAccountService studentAccountService,
        NotificationRepository notificationRepository
    ) {
        this.studentAccountService = studentAccountService;
        this.notificationRepository = notificationRepository;
    }

    @GetMapping
    public List<NotificationRecord> listMine(@AuthenticationPrincipal AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return notificationRepository.findRecentByRecipient(student.id());
    }

    @PostMapping("/{notificationId}/read")
    public void markRead(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID notificationId
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        int updated = notificationRepository.markRead(notificationId, student.id());
        if (updated == 0) {
            throw new DomainException("NOTIFICATION_NOT_FOUND", "Notification not found", HttpStatus.NOT_FOUND);
        }
    }
}
