package in.routiq.modules.safety.infrastructure;

import in.routiq.modules.safety.domain.ReportRecord;
import in.routiq.modules.safety.domain.SafetyCheckinRecord;
import in.routiq.modules.safety.domain.SafetyContactRecord;
import in.routiq.modules.safety.domain.SmsTripPassRecord;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for reports, student blocks, safety contacts, and safe-arrival check-ins.
 */
@Repository
public class SafetyRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public SafetyRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ReportRecord createReport(
        UUID reporterStudentId,
        UUID subjectStudentId,
        UUID groupId,
        String reason,
        String details
    ) {
        return jdbc.queryForObject(
            """
            INSERT INTO reports (reporter_student_id, subject_student_id, group_id, reason, details, status)
            VALUES (:reporterId, :subjectId, :groupId, :reason, :details, 'OPEN')
            RETURNING id, reporter_student_id, subject_student_id, group_id, reason, details, status, created_at
            """,
            new MapSqlParameterSource()
                .addValue("reporterId", reporterStudentId)
                .addValue("subjectId", subjectStudentId)
                .addValue("groupId", groupId)
                .addValue("reason", reason)
                .addValue("details", details),
            (rs, rowNum) -> new ReportRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("reporter_student_id")),
                UUID.fromString(rs.getString("subject_student_id")),
                rs.getString("group_id") != null ? UUID.fromString(rs.getString("group_id")) : null,
                rs.getString("reason"),
                rs.getString("details"),
                rs.getString("status"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public List<ReportRecord> findOpenReportsForAdmin() {
        return jdbc.query(
            """
            SELECT id, reporter_student_id, subject_student_id, group_id, reason, details, status, created_at
            FROM reports
            ORDER BY CASE WHEN status = 'OPEN' THEN 0 ELSE 1 END, created_at DESC
            LIMIT 100
            """,
            (rs, rowNum) -> new ReportRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("reporter_student_id")),
                UUID.fromString(rs.getString("subject_student_id")),
                rs.getString("group_id") != null ? UUID.fromString(rs.getString("group_id")) : null,
                rs.getString("reason"),
                rs.getString("details"),
                rs.getString("status"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public void createBlock(UUID blockerStudentId, UUID blockedStudentId) {
        jdbc.update(
            """
            INSERT INTO blocks (blocker_student_id, blocked_student_id)
            VALUES (:blockerId, :blockedId)
            ON CONFLICT (blocker_student_id, blocked_student_id) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("blockerId", blockerStudentId)
                .addValue("blockedId", blockedStudentId)
        );
    }

    public List<UUID> findBlockedStudentIds(UUID blockerStudentId) {
        return jdbc.query(
            """
            SELECT blocked_student_id
            FROM blocks
            WHERE blocker_student_id = :blockerId
            ORDER BY created_at DESC
            """,
            new MapSqlParameterSource("blockerId", blockerStudentId),
            (rs, rowNum) -> UUID.fromString(rs.getString("blocked_student_id"))
        );
    }

    public SafetyContactRecord upsertSafetyContact(
        UUID studentId,
        String contactName,
        String phoneE164,
        boolean smsConsentGranted
    ) {
        return jdbc.queryForObject(
            """
            INSERT INTO safety_contacts (student_id, contact_name, contact_phone_e164, sms_consent_granted)
            VALUES (:studentId, :name, :phone, :consent)
            RETURNING id, student_id, contact_name, contact_phone_e164, verified_at, sms_consent_granted, created_at
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("name", contactName)
                .addValue("phone", phoneE164)
                .addValue("consent", smsConsentGranted),
            (rs, rowNum) -> new SafetyContactRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("contact_name"),
                rs.getString("contact_phone_e164"),
                rs.getTimestamp("verified_at") != null ? rs.getTimestamp("verified_at").toInstant() : null,
                rs.getBoolean("sms_consent_granted"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public List<SafetyContactRecord> findContactsByStudent(UUID studentId) {
        return jdbc.query(
            """
            SELECT id, student_id, contact_name, contact_phone_e164, verified_at, sms_consent_granted, created_at
            FROM safety_contacts
            WHERE student_id = :studentId
            ORDER BY created_at DESC
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> new SafetyContactRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("contact_name"),
                rs.getString("contact_phone_e164"),
                rs.getTimestamp("verified_at") != null ? rs.getTimestamp("verified_at").toInstant() : null,
                rs.getBoolean("sms_consent_granted"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public void createPendingCheckin(UUID groupId, UUID studentId, Instant promptedAt) {
        jdbc.update(
            """
            INSERT INTO safety_checkins (group_id, student_id, prompted_at, outcome)
            VALUES (:groupId, :studentId, :promptedAt, 'PENDING')
            ON CONFLICT (group_id, student_id) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId)
                .addValue("promptedAt", Timestamp.from(promptedAt))
        );
    }

    public Optional<SafetyCheckinRecord> findCheckin(UUID groupId, UUID studentId) {
        var rows = jdbc.query(
            """
            SELECT id, group_id, student_id, prompted_at, response_at, outcome, escalation_sms_sent_at
            FROM safety_checkins
            WHERE group_id = :groupId AND student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId),
            (rs, rowNum) -> mapCheckin(rs)
        );
        return rows.stream().findFirst();
    }

    public SafetyCheckinRecord respondToCheckin(UUID groupId, UUID studentId, String outcome, Instant respondedAt) {
        return jdbc.queryForObject(
            """
            INSERT INTO safety_checkins (group_id, student_id, prompted_at, response_at, outcome)
            VALUES (:groupId, :studentId, :respondedAt, :respondedAt, :outcome)
            ON CONFLICT (group_id, student_id) DO UPDATE SET
                response_at = EXCLUDED.response_at,
                outcome = EXCLUDED.outcome
            RETURNING id, group_id, student_id, prompted_at, response_at, outcome, escalation_sms_sent_at
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId)
                .addValue("respondedAt", Timestamp.from(respondedAt))
                .addValue("outcome", outcome),
            (rs, rowNum) -> mapCheckin(rs)
        );
    }

    public Optional<ContactVerificationRow> findContactForVerification(UUID contactId, UUID studentId) {
        var rows = jdbc.query(
            """
            SELECT id, student_id, contact_name, contact_phone_e164, verified_at, sms_consent_granted,
                   verification_code_hash, verification_expires_at, verification_attempts, last_verification_sent_at,
                   created_at
            FROM safety_contacts
            WHERE id = :contactId AND student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("contactId", contactId)
                .addValue("studentId", studentId),
            (rs, rowNum) -> new ContactVerificationRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("contact_name"),
                rs.getString("contact_phone_e164"),
                rs.getTimestamp("verified_at") != null ? rs.getTimestamp("verified_at").toInstant() : null,
                rs.getBoolean("sms_consent_granted"),
                rs.getString("verification_code_hash"),
                rs.getTimestamp("verification_expires_at") != null
                    ? rs.getTimestamp("verification_expires_at").toInstant()
                    : null,
                rs.getInt("verification_attempts"),
                rs.getTimestamp("last_verification_sent_at") != null
                    ? rs.getTimestamp("last_verification_sent_at").toInstant()
                    : null,
                rs.getTimestamp("created_at").toInstant()
            )
        );
        return rows.stream().findFirst();
    }

    public void storeVerificationChallenge(
        UUID contactId,
        UUID studentId,
        String codeHash,
        Instant expiresAt,
        Instant sentAt
    ) {
        jdbc.update(
            """
            UPDATE safety_contacts
            SET verification_code_hash = :codeHash,
                verification_expires_at = :expiresAt,
                verification_attempts = 0,
                last_verification_sent_at = :sentAt,
                updated_at = now()
            WHERE id = :contactId AND student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("contactId", contactId)
                .addValue("studentId", studentId)
                .addValue("codeHash", codeHash)
                .addValue("expiresAt", Timestamp.from(expiresAt))
                .addValue("sentAt", Timestamp.from(sentAt))
        );
    }

    public void incrementVerificationAttempt(UUID contactId, UUID studentId) {
        jdbc.update(
            """
            UPDATE safety_contacts
            SET verification_attempts = verification_attempts + 1,
                updated_at = now()
            WHERE id = :contactId AND student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("contactId", contactId)
                .addValue("studentId", studentId)
        );
    }

    public SafetyContactRecord markContactVerified(UUID contactId, UUID studentId, Instant verifiedAt) {
        return jdbc.queryForObject(
            """
            UPDATE safety_contacts
            SET verified_at = COALESCE(verified_at, :verifiedAt),
                verification_code_hash = NULL,
                verification_expires_at = NULL,
                verification_attempts = 0,
                updated_at = now()
            WHERE id = :contactId AND student_id = :studentId
            RETURNING id, student_id, contact_name, contact_phone_e164, verified_at, sms_consent_granted, created_at
            """,
            new MapSqlParameterSource()
                .addValue("contactId", contactId)
                .addValue("studentId", studentId)
                .addValue("verifiedAt", Timestamp.from(verifiedAt)),
            (rs, rowNum) -> new SafetyContactRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("contact_name"),
                rs.getString("contact_phone_e164"),
                rs.getTimestamp("verified_at") != null ? rs.getTimestamp("verified_at").toInstant() : null,
                rs.getBoolean("sms_consent_granted"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public List<SafetyContactRecord> findVerifiedConsentedContacts(UUID studentId) {
        return jdbc.query(
            """
            SELECT id, student_id, contact_name, contact_phone_e164, verified_at, sms_consent_granted, created_at
            FROM safety_contacts
            WHERE student_id = :studentId
              AND verified_at IS NOT NULL
              AND sms_consent_granted = TRUE
            ORDER BY created_at DESC
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> new SafetyContactRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("contact_name"),
                rs.getString("contact_phone_e164"),
                rs.getTimestamp("verified_at") != null ? rs.getTimestamp("verified_at").toInstant() : null,
                rs.getBoolean("sms_consent_granted"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public int countSmsPassesBySenderAndGroup(UUID groupId, UUID senderStudentId) {
        Integer count = jdbc.queryForObject(
            """
            SELECT count(*)
            FROM sms_trip_passes
            WHERE group_id = :groupId AND sender_student_id = :senderId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("senderId", senderStudentId),
            Integer.class
        );
        return count == null ? 0 : count;
    }

    public SmsTripPassRecord insertSmsTripPass(
        UUID groupId,
        UUID senderStudentId,
        UUID safetyContactId,
        String recipientName,
        String recipientPhoneE164,
        String passCode,
        String messageBody,
        String provider,
        String providerMessageId,
        String status,
        String errorMessage,
        Instant sentAt,
        Instant expiresAt
    ) {
        return jdbc.queryForObject(
            """
            INSERT INTO sms_trip_passes (
                group_id, sender_student_id, safety_contact_id, recipient_name, recipient_phone_e164,
                pass_code, message_body, provider, provider_message_id, status, error_message, sent_at, expires_at
            )
            VALUES (
                :groupId, :senderId, :contactId, :recipientName, :recipientPhone,
                :passCode, :messageBody, :provider, :providerMessageId, :status, :errorMessage, :sentAt, :expiresAt
            )
            RETURNING id, group_id, sender_student_id, safety_contact_id, recipient_name, recipient_phone_e164,
                      pass_code, message_body, provider, provider_message_id, status, error_message,
                      sent_at, expires_at, created_at
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("senderId", senderStudentId)
                .addValue("contactId", safetyContactId)
                .addValue("recipientName", recipientName)
                .addValue("recipientPhone", recipientPhoneE164)
                .addValue("passCode", passCode)
                .addValue("messageBody", messageBody)
                .addValue("provider", provider)
                .addValue("providerMessageId", providerMessageId)
                .addValue("status", status)
                .addValue("errorMessage", errorMessage)
                .addValue("sentAt", sentAt != null ? Timestamp.from(sentAt) : null)
                .addValue("expiresAt", Timestamp.from(expiresAt)),
            (rs, rowNum) -> mapSmsTripPass(rs)
        );
    }

    public List<SmsTripPassRecord> findSmsPassesByGroupAndSender(UUID groupId, UUID senderStudentId) {
        return jdbc.query(
            """
            SELECT id, group_id, sender_student_id, safety_contact_id, recipient_name, recipient_phone_e164,
                   pass_code, message_body, provider, provider_message_id, status, error_message,
                   sent_at, expires_at, created_at
            FROM sms_trip_passes
            WHERE group_id = :groupId AND sender_student_id = :senderId
            ORDER BY created_at DESC
            LIMIT 20
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("senderId", senderStudentId),
            (rs, rowNum) -> mapSmsTripPass(rs)
        );
    }

    public List<PendingCheckinEscalationRow> findOverduePendingCheckins(Instant cutoff, int limit) {
        return jdbc.query(
            """
            SELECT sc.id AS checkin_id,
                   sc.group_id,
                   sc.student_id,
                   COALESCE(sp.display_name, split_part(s.university_email, '@', 1)) AS student_display_name
            FROM safety_checkins sc
            JOIN students s ON s.id = sc.student_id
            LEFT JOIN student_profiles sp ON sp.student_id = s.id
            WHERE sc.outcome = 'PENDING'
              AND sc.prompted_at < :cutoff
              AND sc.escalation_sms_sent_at IS NULL
            ORDER BY sc.prompted_at ASC
            LIMIT :limit
            """,
            new MapSqlParameterSource()
                .addValue("cutoff", Timestamp.from(cutoff))
                .addValue("limit", limit),
            (rs, rowNum) -> new PendingCheckinEscalationRow(
                UUID.fromString(rs.getString("checkin_id")),
                UUID.fromString(rs.getString("group_id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("student_display_name")
            )
        );
    }

    public void markCheckinEscalated(UUID checkinId, Instant responseAt, Instant smsSentAt) {
        jdbc.update(
            """
            UPDATE safety_checkins
            SET outcome = 'ESCALATED',
                response_at = COALESCE(response_at, :responseAt),
                escalation_sms_sent_at = COALESCE(escalation_sms_sent_at, :smsSentAt)
            WHERE id = :checkinId AND outcome = 'PENDING'
            """,
            new MapSqlParameterSource()
                .addValue("checkinId", checkinId)
                .addValue("responseAt", Timestamp.from(responseAt))
                .addValue("smsSentAt", Timestamp.from(smsSentAt))
        );
    }

    private SafetyCheckinRecord mapCheckin(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new SafetyCheckinRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("group_id")),
            UUID.fromString(rs.getString("student_id")),
            rs.getTimestamp("prompted_at").toInstant(),
            rs.getTimestamp("response_at") != null ? rs.getTimestamp("response_at").toInstant() : null,
            rs.getString("outcome"),
            rs.getTimestamp("escalation_sms_sent_at") != null
                ? rs.getTimestamp("escalation_sms_sent_at").toInstant()
                : null
        );
    }

    private SmsTripPassRecord mapSmsTripPass(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new SmsTripPassRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("group_id")),
            UUID.fromString(rs.getString("sender_student_id")),
            rs.getString("safety_contact_id") != null ? UUID.fromString(rs.getString("safety_contact_id")) : null,
            rs.getString("recipient_name"),
            rs.getString("recipient_phone_e164"),
            rs.getString("pass_code"),
            rs.getString("message_body"),
            rs.getString("provider"),
            rs.getString("provider_message_id"),
            rs.getString("status"),
            rs.getString("error_message"),
            rs.getTimestamp("sent_at") != null ? rs.getTimestamp("sent_at").toInstant() : null,
            rs.getTimestamp("expires_at").toInstant(),
            rs.getTimestamp("created_at").toInstant()
        );
    }

    /**
     * Contact row including hashed OTP verification state (never exposed in API responses).
     */
    public record ContactVerificationRow(
        UUID id,
        UUID studentId,
        String contactName,
        String contactPhoneE164,
        Instant verifiedAt,
        boolean smsConsentGranted,
        String verificationCodeHash,
        Instant verificationExpiresAt,
        int verificationAttempts,
        Instant lastVerificationSentAt,
        Instant createdAt
    ) {
    }

    /**
     * Pending safe-arrival check-in eligible for automated escalation.
     */
    public record PendingCheckinEscalationRow(
        UUID checkinId,
        UUID groupId,
        UUID studentId,
        String studentDisplayName
    ) {
    }
}
