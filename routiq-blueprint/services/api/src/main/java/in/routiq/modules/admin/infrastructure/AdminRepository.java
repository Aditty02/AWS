package in.routiq.modules.admin.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for privileged admin moderation, verified pickup points, and audit logs.
 */
@Repository
public class AdminRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public AdminRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int updateStudentStatus(UUID studentId, String status) {
        return jdbc.update(
            """
            UPDATE students
            SET status = :status, updated_at = now()
            WHERE id = :id
            """,
            new MapSqlParameterSource()
                .addValue("id", studentId)
                .addValue("status", status)
        );
    }

    public UUID upsertVerifiedPickupPoint(
        String name,
        double latitude,
        double longitude,
        String source,
        UUID verifiedBy,
        Instant verifiedAt,
        String accessNotes,
        String activeHours
    ) {
        return jdbc.queryForObject(
            """
            INSERT INTO pickup_points (
                name, point_geog, verification_state, source, verified_by, verified_at, access_notes, active_hours, enabled
            )
            VALUES (
                :name,
                ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                'VERIFIED',
                :source,
                :verifiedBy,
                :verifiedAt,
                :accessNotes,
                :activeHours,
                TRUE
            )
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("name", name)
                .addValue("lat", latitude)
                .addValue("lng", longitude)
                .addValue("source", source)
                .addValue("verifiedBy", verifiedBy)
                .addValue("verifiedAt", Timestamp.from(verifiedAt))
                .addValue("accessNotes", accessNotes)
                .addValue("activeHours", activeHours),
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );
    }

    public void appendAuditEvent(
        UUID actorStudentId,
        String action,
        String targetType,
        UUID targetId,
        String reason
    ) {
        jdbc.update(
            """
            INSERT INTO admin_audit_events (actor_student_id, action, target_type, target_id, reason)
            VALUES (:actorId, :action, :targetType, :targetId, :reason)
            """,
            new MapSqlParameterSource()
                .addValue("actorId", actorStudentId)
                .addValue("action", action)
                .addValue("targetType", targetType)
                .addValue("targetId", targetId)
                .addValue("reason", reason)
        );
    }
}
