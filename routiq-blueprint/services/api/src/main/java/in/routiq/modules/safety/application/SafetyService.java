package in.routiq.modules.safety.application;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.rides.infrastructure.RideGroupRepository;
import in.routiq.modules.safety.domain.ReportRecord;
import in.routiq.modules.safety.domain.SafetyCheckinRecord;
import in.routiq.modules.safety.domain.SafetyContactRecord;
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
 * Application service for reporting, blocking, safety contacts, and post-trip safe-arrival check-ins.
 */
@Service
public class SafetyService {

    private static final Set<String> ALLOWED_CHECKIN_OUTCOMES = Set.of("SAFE_CONFIRMED", "CANCELLED");

    private final StudentAccountService studentAccountService;
    private final SafetyRepository safetyRepository;
    private final RideGroupRepository rideGroupRepository;
    private final Clock clock;

    public SafetyService(
        StudentAccountService studentAccountService,
        SafetyRepository safetyRepository,
        RideGroupRepository rideGroupRepository,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.safetyRepository = safetyRepository;
        this.rideGroupRepository = rideGroupRepository;
        this.clock = clock;
    }

    @Transactional
    public ReportRecord submitReport(
        AuthenticatedStudent principal,
        UUID subjectStudentId,
        UUID groupId,
        String reason,
        String details
    ) {
        StudentRecord reporter = studentAccountService.requireActiveStudent(principal);
        if (reporter.id().equals(subjectStudentId)) {
            throw new DomainException("VALIDATION_FAILED", "Cannot report yourself", HttpStatus.BAD_REQUEST);
        }
        String cleanDetails = (details == null || details.isBlank()) ? null : details.trim();
        return safetyRepository.createReport(reporter.id(), subjectStudentId, groupId, reason.trim(), cleanDetails);
    }

    @Transactional
    public void blockStudent(AuthenticatedStudent principal, UUID blockedStudentId) {
        StudentRecord blocker = studentAccountService.requireActiveStudent(principal);
        if (blocker.id().equals(blockedStudentId)) {
            throw new DomainException("VALIDATION_FAILED", "Cannot block yourself", HttpStatus.BAD_REQUEST);
        }
        safetyRepository.createBlock(blocker.id(), blockedStudentId);
    }

    @Transactional(readOnly = true)
    public List<UUID> listBlockedStudents(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return safetyRepository.findBlockedStudentIds(student.id());
    }

    @Transactional(readOnly = true)
    public List<SafetyContactRecord> listMyContacts(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return safetyRepository.findContactsByStudent(student.id());
    }

    @Transactional
    public SafetyContactRecord addContact(
        AuthenticatedStudent principal,
        String contactName,
        String phoneE164,
        boolean smsConsentGranted
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        String normalizedPhone = phoneE164.trim();
        if (!normalizedPhone.startsWith("+") || normalizedPhone.length() < 8 || normalizedPhone.length() > 24) {
            throw new DomainException("VALIDATION_FAILED", "Phone number must be in E.164 format (e.g. +91...)", HttpStatus.BAD_REQUEST);
        }
        return safetyRepository.upsertSafetyContact(student.id(), contactName.trim(), normalizedPhone, smsConsentGranted);
    }

    @Transactional(readOnly = true)
    public SafetyCheckinRecord getCheckinStatus(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (!rideGroupRepository.isActiveMember(groupId, student.id())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN);
        }
        return safetyRepository.findCheckin(groupId, student.id())
            .orElseThrow(() -> new DomainException("CHECKIN_NOT_FOUND", "Safe-arrival prompt not created yet", HttpStatus.NOT_FOUND));
    }

    @Transactional
    public SafetyCheckinRecord respondSafeArrival(
        AuthenticatedStudent principal,
        UUID groupId,
        String outcome
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (!rideGroupRepository.isActiveMember(groupId, student.id())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN);
        }
        String normalized = outcome == null ? "SAFE_CONFIRMED" : outcome.trim().toUpperCase();
        if (!ALLOWED_CHECKIN_OUTCOMES.contains(normalized)) {
            throw new DomainException("VALIDATION_FAILED", "outcome must be SAFE_CONFIRMED or CANCELLED", HttpStatus.BAD_REQUEST);
        }
        return safetyRepository.respondToCheckin(groupId, student.id(), normalized, Instant.now(clock));
    }
}
