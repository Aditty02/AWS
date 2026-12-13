package in.routiq.modules.safety.application;

import in.routiq.common.DomainException;
import in.routiq.common.EphemeralCacheStore;
import in.routiq.common.IdempotencyService;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.notifications.domain.SmsProvider;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.domain.RideGroupDetail;
import in.routiq.modules.rides.infrastructure.RideGroupRepository;
import in.routiq.modules.safety.domain.ReportRecord;
import in.routiq.modules.safety.domain.SafetyCheckinRecord;
import in.routiq.modules.safety.domain.SafetyContactRecord;
import in.routiq.modules.safety.domain.SmsTripPassRecord;
import in.routiq.modules.safety.infrastructure.SafetyRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Application service for reporting, blocking, verified safety contacts,
 * no-smartphone SMS trip passes, and post-trip safe-arrival check-ins/escalations.
 */
@Service
public class SafetyService {

    private static final Set<String> ALLOWED_CHECKIN_OUTCOMES = Set.of("SAFE_CONFIRMED", "CANCELLED");
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter IST_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm").withZone(CAMPUS_ZONE);
    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int MAX_OTP_VERIFY_ATTEMPTS = 5;
    private static final int MAX_OTP_SENDS_PER_WINDOW = 3;
    private static final Duration OTP_RATE_LIMIT_WINDOW = Duration.ofMinutes(10);
    private static final Duration SMS_PASS_RATE_WINDOW = Duration.ofHours(6);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final StudentAccountService studentAccountService;
    private final SafetyRepository safetyRepository;
    private final RideGroupRepository rideGroupRepository;
    private final NotificationRepository notificationRepository;
    private final SmsProvider smsProvider;
    private final EphemeralCacheStore cacheStore;
    private final IdempotencyService idempotencyService;
    private final RoutiqProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SafetyService(
        StudentAccountService studentAccountService,
        SafetyRepository safetyRepository,
        RideGroupRepository rideGroupRepository,
        NotificationRepository notificationRepository,
        SmsProvider smsProvider,
        EphemeralCacheStore cacheStore,
        IdempotencyService idempotencyService,
        RoutiqProperties properties,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.safetyRepository = safetyRepository;
        this.rideGroupRepository = rideGroupRepository;
        this.notificationRepository = notificationRepository;
        this.smsProvider = smsProvider;
        this.cacheStore = cacheStore;
        this.idempotencyService = idempotencyService;
        this.properties = properties;
        this.objectMapper = objectMapper;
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
        if (groupId != null && !rideGroupRepository.isActiveMember(groupId, reporter.id())) {
            throw new DomainException(
                "NOT_GROUP_MEMBER",
                "Cannot submit a report for a group you are not a member of",
                HttpStatus.FORBIDDEN
            );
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
            throw new DomainException(
                "VALIDATION_FAILED",
                "Phone number must be in E.164 format (e.g. +91...)",
                HttpStatus.BAD_REQUEST
            );
        }
        return safetyRepository.upsertSafetyContact(student.id(), contactName.trim(), normalizedPhone, smsConsentGranted);
    }

    @Transactional
    public ContactVerificationStatus requestContactVerification(AuthenticatedStudent principal, UUID contactId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        var contact = safetyRepository.findContactForVerification(contactId, student.id())
            .orElseThrow(() -> new DomainException("CONTACT_NOT_FOUND", "Safety contact not found", HttpStatus.NOT_FOUND));

        long sendCount = cacheStore.incrementCounter(
            "sms-contact-otp",
            student.id() + ":" + contactId,
            OTP_RATE_LIMIT_WINDOW
        );
        if (sendCount > MAX_OTP_SENDS_PER_WINDOW) {
            throw new DomainException(
                "RATE_LIMITED",
                "Too many verification requests; please wait before requesting another code",
                HttpStatus.TOO_MANY_REQUESTS
            );
        }

        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(OTP_EXPIRY_MINUTES, ChronoUnit.MINUTES);
        String otp = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        String otpHash = hmacOtpHash(contact.id(), otp);
        safetyRepository.storeVerificationChallenge(contact.id(), student.id(), otpHash, expiresAt, now);

        String smsBody = "Routiq emergency contact code: " + otp
            + ". Valid for " + OTP_EXPIRY_MINUTES + " min. Share only if confirming safety contact for a KIIT student.";
        var receipt = smsProvider.send(new SmsProvider.SmsMessage(
            contact.contactPhoneE164(),
            smsBody,
            "SAFETY_CONTACT_OTP",
            contact.id().toString()
        ));

        return new ContactVerificationStatus(
            contact.id(),
            receipt.provider(),
            receipt.status(),
            expiresAt
        );
    }

    @Transactional
    public SafetyContactRecord confirmContactVerification(
        AuthenticatedStudent principal,
        UUID contactId,
        String code
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        var contact = safetyRepository.findContactForVerification(contactId, student.id())
            .orElseThrow(() -> new DomainException("CONTACT_NOT_FOUND", "Safety contact not found", HttpStatus.NOT_FOUND));

        Instant now = Instant.now(clock);
        if (contact.verificationCodeHash() == null || contact.verificationExpiresAt() == null) {
            throw new DomainException(
                "OTP_NOT_REQUESTED",
                "Request a verification code first",
                HttpStatus.BAD_REQUEST
            );
        }
        if (contact.verificationAttempts() >= MAX_OTP_VERIFY_ATTEMPTS) {
            throw new DomainException(
                "OTP_MAX_ATTEMPTS",
                "Maximum verification attempts reached; request a new code",
                HttpStatus.TOO_MANY_REQUESTS
            );
        }
        if (now.isAfter(contact.verificationExpiresAt())) {
            throw new DomainException("OTP_EXPIRED", "Verification code expired", HttpStatus.BAD_REQUEST);
        }

        String candidateHash = hmacOtpHash(contact.id(), code == null ? "" : code.trim());
        boolean matches = MessageDigest.isEqual(
            candidateHash.getBytes(StandardCharsets.UTF_8),
            contact.verificationCodeHash().getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            safetyRepository.incrementVerificationAttempt(contact.id(), student.id());
            throw new DomainException("INVALID_OTP", "Verification code does not match", HttpStatus.BAD_REQUEST);
        }

        return safetyRepository.markContactVerified(contact.id(), student.id(), now);
    }

    @Transactional
    public SmsTripPassRecord sendSmsTripPass(
        AuthenticatedStudent principal,
        UUID groupId,
        UUID safetyContactId,
        String idempotencyKey
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (!rideGroupRepository.isActiveMember(groupId, student.id())) {
            throw new DomainException(
                "NOT_GROUP_MEMBER",
                "You can only send a trip pass for an active ride group you belong to",
                HttpStatus.FORBIDDEN
            );
        }

        String op = "SMS_TRIP_PASS:" + groupId;
        var existing = idempotencyService.findExisting(student.id(), op, idempotencyKey, SmsTripPassRecord.class);
        if (existing.isPresent()) {
            return existing.get();
        }

        RideGroupDetail group = rideGroupRepository.findDetailById(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));
        if ("CANCELLED".equals(group.status()) || "COMPLETED".equals(group.status())) {
            throw new DomainException(
                "TRIP_NOT_ELIGIBLE",
                "Cannot send a new trip pass after a ride has completed or been cancelled",
                HttpStatus.BAD_REQUEST
            );
        }

        var contact = safetyRepository.findContactForVerification(safetyContactId, student.id())
            .orElseThrow(() -> new DomainException("CONTACT_NOT_FOUND", "Safety contact not found", HttpStatus.NOT_FOUND));
        if (!contact.smsConsentGranted()) {
            throw new DomainException(
                "SMS_CONSENT_REQUIRED",
                "Explicit SMS consent is required before sending trip details to a contact",
                HttpStatus.BAD_REQUEST
            );
        }
        if (contact.verifiedAt() == null) {
            throw new DomainException(
                "CONTACT_NOT_VERIFIED",
                "Verify your emergency contact via SMS code before sending a trip pass",
                HttpStatus.BAD_REQUEST
            );
        }

        int maxPasses = properties.integrations().sms().maxPassesPerGroup();
        long windowCount = cacheStore.incrementCounter(
            "sms-trip-pass",
            student.id() + ":" + groupId,
            SMS_PASS_RATE_WINDOW
        );
        int persistedCount = safetyRepository.countSmsPassesBySenderAndGroup(groupId, student.id());
        if (windowCount > maxPasses || persistedCount >= maxPasses) {
            throw new DomainException(
                "SMS_PASS_RATE_LIMITED",
                "Maximum SMS trip passes reached for this ride group",
                HttpStatus.TOO_MANY_REQUESTS
            );
        }

        String senderName = group.members().stream()
            .filter(m -> m.studentId().equals(student.id()))
            .map(RideGroupDetail.RideGroupMemberView::displayName)
            .findFirst()
            .orElse(student.universityEmail());
        String driverName = group.members().stream()
            .filter(m -> "DRIVER".equals(m.tripRole()))
            .map(RideGroupDetail.RideGroupMemberView::displayName)
            .findFirst()
            .orElse("Driver");

        var vehicleOpt = rideGroupRepository.findVehicleSummary(groupId);
        String vehicleLine = vehicleOpt.map(v -> {
            String last4 = v.registrationLast4() != null ? " (.." + v.registrationLast4() + ")" : "";
            String model = v.makeModel() != null && !v.makeModel().isBlank() ? " " + v.makeModel() : "";
            return v.wheelerCount() + "W " + v.color() + model + last4;
        }).orElse("Registered campus vehicle");

        String fareText = extractFareText(group.lockedFarePolicyJson());
        String passCode = "RQ-" + String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        String smsBody = "Routiq Pass " + passCode + ": " + senderName
            + " riding " + group.originLabel() + " -> " + group.destinationLabel()
            + " (" + IST_TIME_FMT.format(group.departureStart()) + " IST). Driver: " + driverName
            + ", Vehicle: " + vehicleLine + fareText
            + ". SMS delivery depends on cellular network and does not replace emergency services.";

        var dispatch = smsProvider.send(new SmsProvider.SmsMessage(
            contact.contactPhoneE164(),
            smsBody,
            "NO_SMARTPHONE_TRIP_PASS",
            groupId.toString()
        ));

        Instant now = Instant.now(clock);
        Instant expiresAt = group.departureEnd().plus(12, ChronoUnit.HOURS);
        SmsTripPassRecord saved = safetyRepository.insertSmsTripPass(
            groupId,
            student.id(),
            contact.id(),
            contact.contactName(),
            contact.contactPhoneE164(),
            passCode,
            smsBody,
            dispatch.provider(),
            dispatch.providerMessageId(),
            dispatch.status(),
            dispatch.errorMessage(),
            "SENT".equals(dispatch.status()) || "DELIVERED".equals(dispatch.status()) ? now : null,
            expiresAt
        );

        notificationRepository.create(
            student.id(),
            "SMS_TRIP_PASS_SENT",
            serializeJson(java.util.Map.of(
                "groupId", groupId.toString(),
                "passCode", passCode,
                "recipientName", contact.contactName(),
                "status", dispatch.status(),
                "provider", dispatch.provider()
            ))
        );
        rideGroupRepository.appendRideEvent(
            groupId,
            "SMS_TRIP_PASS_SENT",
            serializeJson(java.util.Map.of(
                "passId", saved.id().toString(),
                "passCode", passCode,
                "provider", dispatch.provider(),
                "status", dispatch.status()
            )),
            student.id()
        );
        idempotencyService.save(student.id(), op, idempotencyKey, HttpStatus.CREATED.value(), saved);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<SmsTripPassRecord> listMyTripPassesForGroup(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (!rideGroupRepository.isActiveMember(groupId, student.id())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN);
        }
        return safetyRepository.findSmsPassesByGroupAndSender(groupId, student.id());
    }

    @Transactional(readOnly = true)
    public SafetyCheckinRecord getCheckinStatus(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (!rideGroupRepository.isActiveMember(groupId, student.id())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN);
        }
        return safetyRepository.findCheckin(groupId, student.id())
            .orElseThrow(() -> new DomainException(
                "CHECKIN_NOT_FOUND",
                "Safe-arrival prompt not created yet",
                HttpStatus.NOT_FOUND
            ));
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
        String normalized = outcome == null ? "SAFE_CONFIRMED" : outcome.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_CHECKIN_OUTCOMES.contains(normalized)) {
            throw new DomainException(
                "VALIDATION_FAILED",
                "outcome must be SAFE_CONFIRMED or CANCELLED",
                HttpStatus.BAD_REQUEST
            );
        }
        return safetyRepository.respondToCheckin(groupId, student.id(), normalized, Instant.now(clock));
    }

    /**
     * Escalates overdue {@code PENDING} safe-arrival check-ins by notifying verified, consented safety contacts.
     */
    @Transactional
    public int escalateOverdueCheckins() {
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(properties.integrations().sms().escalationDelayMinutes(), ChronoUnit.MINUTES);
        var overdue = safetyRepository.findOverduePendingCheckins(cutoff, 50);
        int escalatedCount = 0;

        for (var row : overdue) {
            var contacts = safetyRepository.findVerifiedConsentedContacts(row.studentId());
            if (contacts.isEmpty()) {
                continue;
            }
            Instant smsSentAt = null;
            for (var contact : contacts) {
                String body = "Routiq Safe-Arrival Alert: " + row.studentDisplayName()
                    + " has not confirmed arrival after their ride ended. Please check in directly. "
                    + "SMS delivery depends on network coverage and does not replace emergency services.";
                var result = smsProvider.send(new SmsProvider.SmsMessage(
                    contact.contactPhoneE164(),
                    body,
                    "SAFE_ARRIVAL_ESCALATION",
                    row.groupId().toString()
                ));
                if ("SENT".equals(result.status()) || "DELIVERED".equals(result.status())) {
                    smsSentAt = now;
                }
            }
            if (smsSentAt != null) {
                safetyRepository.markCheckinEscalated(row.checkinId(), now, smsSentAt);
                notificationRepository.create(
                    row.studentId(),
                    "SAFE_ARRIVAL_ESCALATED",
                    serializeJson(java.util.Map.of(
                        "groupId", row.groupId().toString(),
                        "escalatedContacts", contacts.size(),
                        "escalatedAt", now.toString()
                    ))
                );
                escalatedCount++;
            }
        }
        return escalatedCount;
    }

    private String hmacOtpHash(UUID contactId, String otp) {
        String secret = properties.integrations().sms().otpHmacSecret();
        if (secret == null || secret.isBlank()) {
            secret = "routiq-local-dev-otp-hmac-key";
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((contactId + ":" + otp).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new DomainException("INTERNAL_ERROR", "Could not hash OTP challenge", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String extractFareText(String lockedFarePolicyJson) {
        if (lockedFarePolicyJson == null || lockedFarePolicyJson.isBlank()) {
            return "";
        }
        try {
            JsonNode node = objectMapper.readTree(lockedFarePolicyJson);
            if (node.has("maxFarePerSeatInr")) {
                return ", Fare cap: Rs " + Math.round(node.get("maxFarePerSeatInr").asDouble());
            }
            return "";
        } catch (Exception ex) {
            return "";
        }
    }

    private String serializeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    /**
     * Public verification dispatch metadata returned without leaking any OTP value.
     */
    public record ContactVerificationStatus(
        UUID contactId,
        String provider,
        String dispatchStatus,
        Instant expiresAt
    ) {
    }
}
