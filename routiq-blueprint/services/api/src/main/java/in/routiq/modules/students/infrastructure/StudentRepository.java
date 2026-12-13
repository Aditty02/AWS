package in.routiq.modules.students.infrastructure;

import in.routiq.modules.students.domain.StudentProfileRecord;
import in.routiq.modules.students.domain.StudentRecord;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for verified student accounts and private profiles.
 */
@Repository
public class StudentRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public StudentRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<StudentRecord> findByFirebaseUid(String firebaseUid) {
        var rows = jdbc.query(
            """
            SELECT id, firebase_uid, university_email, role, status, verified_at, terms_accepted_at
            FROM students
            WHERE firebase_uid = :uid
            """,
            new MapSqlParameterSource("uid", firebaseUid),
            (rs, rowNum) -> new StudentRecord(
                UUID.fromString(rs.getString("id")),
                rs.getString("firebase_uid"),
                rs.getString("university_email"),
                rs.getString("role"),
                rs.getString("status"),
                rs.getTimestamp("verified_at").toInstant(),
                rs.getTimestamp("terms_accepted_at") != null ? rs.getTimestamp("terms_accepted_at").toInstant() : null
            )
        );
        return rows.stream().findFirst();
    }

    public StudentRecord createStudentWithDefaultProfile(String firebaseUid, String universityEmail, Instant now) {
        UUID studentId = jdbc.queryForObject(
            """
            INSERT INTO students (firebase_uid, university_email, role, status, verified_at)
            VALUES (:uid, :email, 'STUDENT', 'ACTIVE', :verifiedAt)
            ON CONFLICT (firebase_uid) DO UPDATE SET updated_at = now()
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("uid", firebaseUid)
                .addValue("email", universityEmail)
                .addValue("verifiedAt", Timestamp.from(now)),
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );

        String fallbackName = universityEmail.contains("@")
            ? universityEmail.substring(0, universityEmail.indexOf('@'))
            : "Student";

        jdbc.update(
            """
            INSERT INTO student_profiles (student_id, display_name, group_preference)
            VALUES (:studentId, :displayName, 'MIXED')
            ON CONFLICT (student_id) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("displayName", fallbackName)
        );

        return findByFirebaseUid(firebaseUid).orElseThrow();
    }

    public StudentProfileRecord findProfile(UUID studentId) {
        var rows = jdbc.query(
            """
            SELECT display_name, avatar_ref, gender_optional, group_preference,
                   preferred_wheeler_count, privacy_flags::text AS privacy_flags
            FROM student_profiles
            WHERE student_id = :studentId
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> new StudentProfileRecord(
                rs.getString("display_name"),
                rs.getString("avatar_ref"),
                rs.getString("gender_optional"),
                rs.getString("group_preference"),
                rs.getObject("preferred_wheeler_count", Integer.class),
                rs.getString("privacy_flags")
            )
        );
        return rows.stream().findFirst().orElse(new StudentProfileRecord("Student", null, null, "MIXED", null, "{}"));
    }

    public void updateProfile(UUID studentId, String displayName, String avatarRef, Instant termsAcceptedAt) {
        jdbc.update(
            """
            UPDATE student_profiles
            SET display_name = COALESCE(:displayName, display_name),
                avatar_ref = COALESCE(:avatarRef, avatar_ref),
                updated_at = now()
            WHERE student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("displayName", displayName)
                .addValue("avatarRef", avatarRef)
        );

        if (termsAcceptedAt != null) {
            jdbc.update(
                """
                UPDATE students
                SET terms_accepted_at = COALESCE(terms_accepted_at, :termsAcceptedAt),
                    updated_at = now()
                WHERE id = :studentId
                """,
                new MapSqlParameterSource()
                    .addValue("studentId", studentId)
                    .addValue("termsAcceptedAt", Timestamp.from(termsAcceptedAt))
            );
        }
    }

    public void updatePreferences(
        UUID studentId,
        String genderOptional,
        String groupPreference,
        Integer preferredWheelerCount,
        String privacyFlagsJson
    ) {
        jdbc.update(
            """
            UPDATE student_profiles
            SET gender_optional = :genderOptional,
                group_preference = :groupPreference,
                preferred_wheeler_count = :wheelerCount,
                privacy_flags = CAST(:privacyFlags AS jsonb),
                updated_at = now()
            WHERE student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("genderOptional", genderOptional)
                .addValue("groupPreference", groupPreference)
                .addValue("wheelerCount", preferredWheelerCount)
                .addValue("privacyFlags", privacyFlagsJson == null || privacyFlagsJson.isBlank() ? "{}" : privacyFlagsJson)
        );
    }
}
