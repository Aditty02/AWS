package in.routiq.modules.safety.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.safety.application.SafetyService;
import in.routiq.modules.safety.domain.ReportRecord;
import in.routiq.modules.safety.domain.SafetyCheckinRecord;
import in.routiq.modules.safety.domain.SafetyContactRecord;
import in.routiq.modules.safety.domain.SmsTripPassRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Safety reporting, blocking, verified emergency contacts, no-smartphone SMS trip passes,
 * and safe-arrival check-in endpoints.
 */
@RestController
@RequestMapping("/api/v1")
public class SafetyController {

    private final SafetyService safetyService;

    public SafetyController(SafetyService safetyService) {
        this.safetyService = safetyService;
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ReportRecord submitReport(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody CreateReportRequest request
    ) {
        return safetyService.submitReport(
            principal,
            request.subjectStudentId(),
            request.groupId(),
            request.reason(),
            request.details()
        );
    }

    @PostMapping("/blocks")
    @ResponseStatus(HttpStatus.CREATED)
    public void blockStudent(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody BlockRequest request
    ) {
        safetyService.blockStudent(principal, request.blockedStudentId());
    }

    @GetMapping("/blocks")
    public List<UUID> listBlocked(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return safetyService.listBlockedStudents(principal);
    }

    @GetMapping("/me/safety-contacts")
    public List<SafetyContactRecord> listContacts(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return safetyService.listMyContacts(principal);
    }

    @PostMapping("/me/safety-contacts")
    @ResponseStatus(HttpStatus.CREATED)
    public SafetyContactRecord addContact(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody CreateContactRequest request
    ) {
        return safetyService.addContact(
            principal,
            request.contactName(),
            request.contactPhoneE164(),
            request.smsConsentGranted()
        );
    }

    @PostMapping("/me/safety-contacts/{contactId}/verify/request")
    public SafetyService.ContactVerificationStatus requestContactVerification(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID contactId
    ) {
        return safetyService.requestContactVerification(principal, contactId);
    }

    @PostMapping("/me/safety-contacts/{contactId}/verify/confirm")
    public SafetyContactRecord confirmContactVerification(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID contactId,
        @Valid @RequestBody ConfirmContactVerificationRequest request
    ) {
        return safetyService.confirmContactVerification(principal, contactId, request.code());
    }

    @PostMapping("/groups/{groupId}/trip-pass/sms")
    @ResponseStatus(HttpStatus.CREATED)
    public SmsTripPassRecord sendSmsTripPass(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody SendSmsTripPassRequest request
    ) {
        return safetyService.sendSmsTripPass(principal, groupId, request.safetyContactId(), idempotencyKey);
    }

    @GetMapping("/groups/{groupId}/trip-pass/sms")
    public List<SmsTripPassRecord> listTripPassesForGroup(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        return safetyService.listMyTripPassesForGroup(principal, groupId);
    }

    @GetMapping("/groups/{groupId}/safe-arrival")
    public SafetyCheckinRecord getCheckin(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        return safetyService.getCheckinStatus(principal, groupId);
    }

    @PostMapping("/groups/{groupId}/safe-arrival-response")
    public SafetyCheckinRecord respondSafeArrival(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @Valid @RequestBody SafeArrivalResponseRequest request
    ) {
        return safetyService.respondSafeArrival(principal, groupId, request.outcome());
    }

    /**
     * Request payload to report a student or trip issue.
     */
    public record CreateReportRequest(
        @NotNull UUID subjectStudentId,
        UUID groupId,
        @NotBlank @Size(max = 120) String reason,
        @Size(max = 2000) String details
    ) {
    }

    /**
     * Request payload to block another student from future matching.
     */
    public record BlockRequest(@NotNull UUID blockedStudentId) {
    }

    /**
     * Request payload to add an emergency / safe-arrival contact.
     */
    public record CreateContactRequest(
        @NotBlank @Size(max = 120) String contactName,
        @NotBlank @Size(max = 24) String contactPhoneE164,
        boolean smsConsentGranted
    ) {
    }

    /**
     * 6-digit numeric verification challenge confirmation request.
     */
    public record ConfirmContactVerificationRequest(
        @NotBlank @Pattern(regexp = "\\d{6}", message = "Verification code must be 6 digits") String code
    ) {
    }

    /**
     * Request payload to dispatch a no-smartphone SMS trip pass to a verified safety contact.
     */
    public record SendSmsTripPassRequest(@NotNull UUID safetyContactId) {
    }

    /**
     * Safe-arrival response payload.
     */
    public record SafeArrivalResponseRequest(@Size(max = 32) String outcome) {
    }
}
