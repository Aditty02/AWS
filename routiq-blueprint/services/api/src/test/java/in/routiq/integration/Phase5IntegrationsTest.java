package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.matching.application.MatchingService;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.notifications.infrastructure.LocalAuditSmsProvider;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.application.RideGroupService;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.safety.application.SafetyService;
import in.routiq.modules.safety.domain.SafetyContactRecord;
import in.routiq.modules.safety.domain.SmsTripPassRecord;
import in.routiq.modules.students.application.MediaUploadService;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.vehicles.application.VehicleService;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * End-to-end Phase 5 PostgreSQL integration checks: verified SMS contacts,
 * no-smartphone SMS trip passes, safe-arrival SMS escalation, and signed media upload seams.
 */
@Tag("integration")
@SpringBootTest
@Transactional
class Phase5IntegrationsTest {

    private static final Pattern OTP_PATTERN = Pattern.compile("\\b(\\d{6})\\b");

    @Autowired
    private StudentAccountService studentAccountService;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private RideService rideService;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private RideGroupService rideGroupService;

    @Autowired
    private SafetyService safetyService;

    @Autowired
    private MediaUploadService mediaUploadService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private LocalAuditSmsProvider smsProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void smsTripPassContactVerificationSafeArrivalEscalationAndUploadSeamsWorkEndToEnd() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var driver = new AuthenticatedStudent("p5-drv-" + suffix, "p5d-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var rider = new AuthenticatedStudent("p5-rdr-" + suffix, "p5r-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var outsider = new AuthenticatedStudent("p5-out-" + suffix, "p5o-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));

        studentAccountService.requireActiveStudent(driver);
        var riderStudent = studentAccountService.requireActiveStudent(rider);
        studentAccountService.requireActiveStudent(outsider);

        VehicleRecord vehicle = vehicleService.register(driver, "THREE_WHEELER", null, "Auto", "Yellow", "5151", 2);
        Instant depStart = Instant.now().plus(2, ChronoUnit.HOURS);
        Instant depEnd = depStart.plus(20, ChronoUnit.MINUTES);

        RideOfferRecord offer = rideService.createOffer(
            driver,
            "p5-o-" + suffix,
            new RideService.CreateOfferCommand(
                vehicle.id(), 20.3555, 85.8189, 20.2682, 85.8435,
                "KIIT Gate 1", "Campus 15", depStart, depEnd, 2, 600, "MIXED"
            )
        );
        rideService.createRequest(
            rider,
            "p5-r-" + suffix,
            new RideService.CreateRequestCommand(
                20.3556, 85.8190, 20.2683, 85.8436,
                "KIIT Gate 1", "Campus 15", depStart, depEnd, 1, 600, 3
            )
        );

        List<MatchProposalRecord> proposals = matchingService.searchAndPropose(driver, offer.id(), 3000.0);
        MatchProposalRecord proposal = proposals.stream()
            .filter(p -> p.riderStudentId().equals(riderStudent.id()))
            .findFirst().orElseThrow();
        matchingService.acceptProposal(driver, proposal.id(), "p5-da-" + suffix);
        MatchProposalRecord confirmed = matchingService.acceptProposal(rider, proposal.id(), "p5-ra-" + suffix);
        UUID groupId = confirmed.confirmedGroupId();

        // Add emergency contact: unverified contact must be blocked from SMS trip passes.
        SafetyContactRecord unconsented = safetyService.addContact(rider, "Parent NoConsent", "+919876500001", false);
        assertThatThrownBy(() -> safetyService.sendSmsTripPass(rider, groupId, unconsented.id(), "p5-nc-" + suffix))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("SMS_CONSENT_REQUIRED");

        SafetyContactRecord contact = safetyService.addContact(rider, "Parent Safe", "+919876543210", true);
        assertThatThrownBy(() -> safetyService.sendSmsTripPass(rider, groupId, contact.id(), "p5-uv-" + suffix))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("CONTACT_NOT_VERIFIED");

        // Request verification code -> wrong code fails, hashed DB column never stores plaintext OTP, valid code verifies.
        safetyService.requestContactVerification(rider, contact.id());
        var dispatchedOtp = smsProvider.lastDispatched().orElseThrow();
        Matcher matcher = OTP_PATTERN.matcher(dispatchedOtp.body());
        assertThat(matcher.find()).isTrue();
        String otp = matcher.group(1);

        String storedHash = jdbcTemplate.queryForObject(
            "SELECT verification_code_hash FROM safety_contacts WHERE id = ?",
            String.class,
            contact.id()
        );
        assertThat(storedHash).isNotBlank().doesNotContain(otp);

        assertThatThrownBy(() -> safetyService.confirmContactVerification(rider, contact.id(), "000000"))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("INVALID_OTP");

        SafetyContactRecord verified = safetyService.confirmContactVerification(rider, contact.id(), otp);
        assertThat(verified.verifiedAt()).isNotNull();

        // Outsider IDOR guard on SMS trip pass endpoints.
        assertThatThrownBy(() -> safetyService.sendSmsTripPass(outsider, groupId, contact.id(), "p5-idor-" + suffix))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");

        // Confirmed rider sends idempotent SMS trip pass.
        SmsTripPassRecord pass1 = safetyService.sendSmsTripPass(rider, groupId, contact.id(), "p5-pass-1-" + suffix);
        assertThat(pass1.status()).isEqualTo("SENT");
        assertThat(pass1.messageBody()).contains("KIIT Gate 1").contains("Campus 15").contains("5151");

        SmsTripPassRecord idempotentReplay = safetyService.sendSmsTripPass(
            rider, groupId, contact.id(), "p5-pass-1-" + suffix
        );
        assertThat(idempotentReplay.id()).isEqualTo(pass1.id());

        // Per-group rate limit blocks after maxPassesPerGroup (3).
        safetyService.sendSmsTripPass(rider, groupId, contact.id(), "p5-pass-2-" + suffix);
        safetyService.sendSmsTripPass(rider, groupId, contact.id(), "p5-pass-3-" + suffix);
        assertThatThrownBy(() -> safetyService.sendSmsTripPass(rider, groupId, contact.id(), "p5-pass-4-" + suffix))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("SMS_PASS_RATE_LIMITED");

        assertThat(safetyService.listMyTripPassesForGroup(rider, groupId)).hasSize(3);

        // Start & complete trip -> overdue safe-arrival check-in escalates via SMS.
        rideGroupService.startTrip(driver, groupId, "p5-start-" + suffix);
        rideGroupService.completeTrip(driver, groupId, "p5-comp-" + suffix);

        jdbcTemplate.update(
            "UPDATE safety_checkins SET prompted_at = now() - interval '30 minutes' WHERE group_id = ? AND student_id = ?",
            groupId,
            riderStudent.id()
        );
        int escalated = safetyService.escalateOverdueCheckins();
        assertThat(escalated).isGreaterThanOrEqualTo(1);
        var checkin = safetyService.getCheckinStatus(rider, groupId);
        assertThat(checkin.outcome()).isEqualTo("ESCALATED");
        assertThat(checkin.escalationSmsSentAt()).isNotNull();
        assertThat(notificationRepository.findRecentByRecipient(riderStudent.id()))
            .anyMatch(n -> "SAFE_ARRIVAL_ESCALATED".equals(n.notificationType()));

        // S3-ready signed upload intent -> confirm updates student avatarRef.
        var intent = mediaUploadService.issuePresignedUpload(rider, "PROFILE_AVATAR", "image/webp");
        assertThat(intent.provider()).isEqualTo("local");
        assertThat(intent.objectKey()).contains(riderStudent.id().toString());
        mediaUploadService.confirmUpload(rider, intent.id());
        assertThat(studentAccountService.getMe(rider).profile().avatarRef()).isEqualTo(intent.objectKey());
    }
}
