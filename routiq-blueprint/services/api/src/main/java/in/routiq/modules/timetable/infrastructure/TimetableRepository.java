package in.routiq.modules.timetable.infrastructure;

import in.routiq.modules.timetable.domain.TimetableEntryRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for student weekly class schedules.
 */
@Repository
public class TimetableRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public TimetableRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<TimetableEntryRecord> findByStudent(UUID studentId) {
        return jdbc.query(
            """
            SELECT id, student_id, weekday, start_time, end_time, timezone, campus_label,
                   ST_Y(campus_geog::geometry) AS campus_lat,
                   ST_X(campus_geog::geometry) AS campus_lng,
                   class_label, created_at
            FROM timetable_entries
            WHERE student_id = :studentId
            ORDER BY weekday ASC, start_time ASC
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> mapRow(rs)
        );
    }

    public List<TimetableEntryRecord> findByStudentAndWeekday(UUID studentId, int weekday) {
        return jdbc.query(
            """
            SELECT id, student_id, weekday, start_time, end_time, timezone, campus_label,
                   ST_Y(campus_geog::geometry) AS campus_lat,
                   ST_X(campus_geog::geometry) AS campus_lng,
                   class_label, created_at
            FROM timetable_entries
            WHERE student_id = :studentId AND weekday = :weekday
            ORDER BY start_time ASC
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("weekday", weekday),
            (rs, rowNum) -> mapRow(rs)
        );
    }

    public List<TimetableEntryRecord> findAllForWeekday(int weekday) {
        return jdbc.query(
            """
            SELECT id, student_id, weekday, start_time, end_time, timezone, campus_label,
                   ST_Y(campus_geog::geometry) AS campus_lat,
                   ST_X(campus_geog::geometry) AS campus_lng,
                   class_label, created_at
            FROM timetable_entries
            WHERE weekday = :weekday
            ORDER BY start_time ASC
            """,
            new MapSqlParameterSource("weekday", weekday),
            (rs, rowNum) -> mapRow(rs)
        );
    }

    public TimetableEntryRecord create(
        UUID studentId,
        int weekday,
        LocalTime startTime,
        LocalTime endTime,
        String timezone,
        String campusLabel,
        Double campusLat,
        Double campusLng,
        String classLabel
    ) {
        String geogSql = (campusLat != null && campusLng != null)
            ? "ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography"
            : "NULL";

        return jdbc.queryForObject(
            """
            INSERT INTO timetable_entries (
                student_id, weekday, start_time, end_time, timezone, campus_label, campus_geog, class_label
            )
            VALUES (
                :studentId, :weekday, :startTime, :endTime, :tz, :campusLabel,
            """ + geogSql + """
                , :classLabel
            )
            RETURNING id, student_id, weekday, start_time, end_time, timezone, campus_label,
                      ST_Y(campus_geog::geometry) AS campus_lat,
                      ST_X(campus_geog::geometry) AS campus_lng,
                      class_label, created_at
            """,
            new MapSqlParameterSource()
                .addValue("studentId", studentId)
                .addValue("weekday", weekday)
                .addValue("startTime", Time.valueOf(startTime))
                .addValue("endTime", Time.valueOf(endTime))
                .addValue("tz", timezone)
                .addValue("campusLabel", campusLabel)
                .addValue("lat", campusLat)
                .addValue("lng", campusLng)
                .addValue("classLabel", classLabel),
            (rs, rowNum) -> mapRow(rs)
        );
    }

    public int deleteOwned(UUID entryId, UUID studentId) {
        return jdbc.update(
            "DELETE FROM timetable_entries WHERE id = :id AND student_id = :studentId",
            new MapSqlParameterSource()
                .addValue("id", entryId)
                .addValue("studentId", studentId)
        );
    }

    private TimetableEntryRecord mapRow(ResultSet rs) throws SQLException {
        return new TimetableEntryRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("student_id")),
            rs.getInt("weekday"),
            rs.getTime("start_time").toLocalTime(),
            rs.getTime("end_time").toLocalTime(),
            rs.getString("timezone"),
            rs.getString("campus_label"),
            rs.getObject("campus_lat", Double.class),
            rs.getObject("campus_lng", Double.class),
            rs.getString("class_label"),
            rs.getTimestamp("created_at").toInstant()
        );
    }
}
