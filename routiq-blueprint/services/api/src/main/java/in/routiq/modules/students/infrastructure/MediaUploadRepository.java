package in.routiq.modules.students.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository tracking issued and confirmed pre-signed media upload intents.
 */
@Repository
public class MediaUploadRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public MediaUploadRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public IntentRow create(
        UUID studentId,
        String purpose,
        String objectKey,
        String contentType,
        String provider,
        Instant expiresAt
    ) {
        return jdbc.queryForObject(
            """
            INSERT INTO media_upload_intents (student_id, purpose, object_key, content_type, provider, status, expires_at)
            VALUES (:studentId, :purpose, :objectKey, :contentType, :provider, 'ISSUED', :expiresAt)
            RETURNING id, student_id, purpose, object_key, content_type, provider, status, expires_at, created_at
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("purpose", purpose)
                .addValue("objectKey", objectKey)
                .addValue("contentType", contentType)
                .addValue("provider", provider)
                .addValue("expiresAt", Timestamp.from(expiresAt)),
            (rs, rowNum) -> new IntentRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("purpose"),
                rs.getString("object_key"),
                rs.getString("content_type"),
                rs.getString("provider"),
                rs.getString("status"),
                rs.getTimestamp("expires_at").toInstant(),
                rs.getTimestamp("created_at").toInstant()
            )
        );
    }

    public Optional<IntentRow> confirmForStudent(UUID intentId, UUID studentId) {
        var rows = jdbc.query(
            """
            UPDATE media_upload_intents
            SET status = 'CONFIRMED'
            WHERE id = :id
              AND student_id = :studentId
              AND status IN ('ISSUED', 'CONFIRMED')
              AND expires_at > now()
            RETURNING id, student_id, purpose, object_key, content_type, provider, status, expires_at, created_at
            """,
            new MapSqlParameterSource()
                .addValue("id", intentId)
                .addValue("studentId", studentId),
            (rs, rowNum) -> new IntentRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("purpose"),
                rs.getString("object_key"),
                rs.getString("content_type"),
                rs.getString("provider"),
                rs.getString("status"),
                rs.getTimestamp("expires_at").toInstant(),
                rs.getTimestamp("created_at").toInstant()
            )
        );
        return rows.stream().findFirst();
    }

    /**
     * Persisted upload intent metadata row.
     */
    public record IntentRow(
        UUID id,
        UUID studentId,
        String purpose,
        String objectKey,
        String contentType,
        String provider,
        String status,
        Instant expiresAt,
        Instant createdAt
    ) {
    }
}
