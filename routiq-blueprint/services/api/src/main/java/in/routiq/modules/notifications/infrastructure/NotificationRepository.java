package in.routiq.modules.notifications.infrastructure;

import in.routiq.modules.notifications.domain.NotificationRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for durable student notification inbox items.
 */
@Repository
public class NotificationRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public NotificationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public NotificationRecord create(UUID recipientStudentId, String type, String payloadJson) {
        return jdbc.queryForObject(
            """
            INSERT INTO notifications (recipient_student_id, notification_type, payload)
            VALUES (:recipientId, :type, CAST(:payload AS jsonb))
            RETURNING id, recipient_student_id, notification_type, payload::text AS payload_text, read_at, created_at
            """,
            new MapSqlParameterSource()
                .addValue("recipientId", recipientStudentId)
                .addValue("type", type)
                .addValue("payload", payloadJson == null || payloadJson.isBlank() ? "{}" : payloadJson),
            (rs, rowNum) -> new NotificationRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("recipient_student_id")),
                rs.getString("notification_type"),
                rs.getString("payload_text"),
                rs.getTimestamp("read_at") != null ? rs.getTimestamp("read_at").toInstant() : null,
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public List<NotificationRecord> findRecentByRecipient(UUID recipientStudentId) {
        return jdbc.query(
            """
            SELECT id, recipient_student_id, notification_type, payload::text AS payload_text, read_at, created_at
            FROM notifications
            WHERE recipient_student_id = :recipientId
            ORDER BY created_at DESC
            LIMIT 50
            """,
            new MapSqlParameterSource("recipientId", recipientStudentId),
            (rs, rowNum) -> new NotificationRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("recipient_student_id")),
                rs.getString("notification_type"),
                rs.getString("payload_text"),
                rs.getTimestamp("read_at") != null ? rs.getTimestamp("read_at").toInstant() : null,
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public int markRead(UUID notificationId, UUID recipientStudentId) {
        return jdbc.update(
            """
            UPDATE notifications
            SET read_at = COALESCE(read_at, now())
            WHERE id = :id AND recipient_student_id = :recipientId
            """,
            new MapSqlParameterSource()
                .addValue("id", notificationId)
                .addValue("recipientId", recipientStudentId)
        );
    }
}
