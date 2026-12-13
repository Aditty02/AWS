package in.routiq.modules.safety.infrastructure;

import in.routiq.modules.safety.domain.ReportRecord;
import in.routiq.modules.safety.domain.SafetyCheckinRecord;
import in.routiq.modules.safety.domain.SafetyContactRecord;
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
            SELECT id, group_id, student_id, prompted_at, response_at, outcome
            FROM safety_checkins
            WHERE group_id = :groupId AND student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId),
            (rs, rowNum) -> new SafetyCheckinRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("group_id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getTimestamp("prompted_at").toInstant(),
                rs.getTimestamp("response_at") != null ? rs.getTimestamp("response_at").toInstant() : null,
                rs.getString("outcome")
            )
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
            RETURNING id, group_id, student_id, prompted_at, response_at, outcome
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId)
                .addValue("respondedAt", Timestamp.from(respondedAt))
                .addValue("outcome", outcome),
            (rs, rowNum) -> new SafetyCheckinRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("group_id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getTimestamp("prompted_at").toInstant(),
                rs.getTimestamp("response_at") != null ? rs.getTimestamp("response_at").toInstant() : null,
                rs.getString("outcome")
            )
        );
    }
}
