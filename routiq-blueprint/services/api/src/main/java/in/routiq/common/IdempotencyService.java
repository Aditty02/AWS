package in.routiq.common;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Persists idempotent API responses per actor and operation in PostgreSQL.
 */
@Service
public class IdempotencyService {

    private static final int MAX_KEY_LENGTH = 128;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public IdempotencyService(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper, Clock clock) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public <T> Optional<T> findExisting(UUID actorStudentId, String operation, String key, Class<T> type) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalizeKey(key);
        var params = new MapSqlParameterSource()
            .addValue("actorId", actorStudentId)
            .addValue("operation", operation)
            .addValue("key", normalized);

        var rows = jdbc.query(
            """
            SELECT response_body::text AS response_body
            FROM idempotency_keys
            WHERE actor_student_id = :actorId
              AND operation = :operation
              AND idempotency_key = :key
              AND expires_at > now()
            """,
            params,
            (rs, rowNum) -> rs.getString("response_body")
        );

        if (rows.isEmpty() || rows.getFirst() == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(rows.getFirst(), type));
        } catch (JacksonException ex) {
            throw new DomainException("INTERNAL_ERROR", "Failed to deserialize cached response", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    public void save(UUID actorStudentId, String operation, String key, int status, Object body) {
        if (key == null || key.isBlank()) {
            return;
        }
        String normalized = normalizeKey(key);
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
        } catch (JacksonException ex) {
            throw new DomainException("INTERNAL_ERROR", "Failed to serialize idempotent response", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        Instant expiresAt = Instant.now(clock).plus(24, ChronoUnit.HOURS);
        var params = new MapSqlParameterSource()
            .addValue("actorId", actorStudentId)
            .addValue("operation", operation)
            .addValue("key", normalized)
            .addValue("status", status)
            .addValue("body", json)
            .addValue("expiresAt", java.sql.Timestamp.from(expiresAt));

        try {
            jdbc.update(
                """
                INSERT INTO idempotency_keys (actor_student_id, operation, idempotency_key, response_status, response_body, expires_at)
                VALUES (:actorId, :operation, :key, :status, CAST(:body AS jsonb), :expiresAt)
                ON CONFLICT (actor_student_id, operation, idempotency_key) DO NOTHING
                """,
                params
            );
        } catch (DuplicateKeyException ignored) {
            // Concurrent duplicate insert resolved safely by unique constraint.
        }
    }

    private String normalizeKey(String key) {
        String trimmed = key.trim();
        if (trimmed.length() > MAX_KEY_LENGTH) {
            throw new DomainException("VALIDATION_FAILED", "Idempotency-Key exceeds 128 characters", HttpStatus.BAD_REQUEST);
        }
        return trimmed;
    }
}
