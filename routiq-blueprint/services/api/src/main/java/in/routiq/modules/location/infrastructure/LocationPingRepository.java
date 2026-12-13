package in.routiq.modules.location.infrastructure;

import in.routiq.modules.location.domain.LocationPingValidator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL + PostGIS repository for ephemeral active-trip location pings, geofences, and route deviation state.
 */
@Repository
public class LocationPingRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public LocationPingRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<LocationPingValidator.PreviousPing> findLatestForMember(UUID groupId, UUID studentId) {
        var rows = jdbc.query(
            """
            SELECT ST_Y(point_geog::geometry) AS lat,
                   ST_X(point_geog::geometry) AS lng,
                   sequence_number,
                   recorded_at
            FROM location_pings
            WHERE group_id = :groupId AND student_id = :studentId
            ORDER BY recorded_at DESC, sequence_number DESC
            LIMIT 1
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId),
            (rs, rowNum) -> new LocationPingValidator.PreviousPing(
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getLong("sequence_number"),
                rs.getTimestamp("recorded_at").toInstant()
            )
        );
        return rows.stream().findFirst();
    }

    public void insertPing(
        UUID groupId,
        UUID studentId,
        double latitude,
        double longitude,
        float accuracyMeters,
        long sequenceNumber,
        Instant recordedAt,
        Instant expiresAt
    ) {
        jdbc.update(
            """
            INSERT INTO location_pings (
                group_id, student_id, point_geog, accuracy_m, sequence_number, recorded_at, expires_at
            )
            VALUES (
                :groupId,
                :studentId,
                ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                :accuracyM,
                :seq,
                :recordedAt,
                :expiresAt
            )
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId)
                .addValue("lat", latitude)
                .addValue("lng", longitude)
                .addValue("accuracyM", accuracyMeters)
                .addValue("seq", sequenceNumber)
                .addValue("recordedAt", Timestamp.from(recordedAt))
                .addValue("expiresAt", Timestamp.from(expiresAt))
        );
    }

    public boolean isWithinPickupPointRadius(UUID pickupPointId, double latitude, double longitude, double radiusMeters) {
        if (pickupPointId == null) {
            return false;
        }
        Boolean inside = jdbc.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM pickup_points
                WHERE id = :pickupPointId
                  AND enabled = TRUE
                  AND ST_DWithin(point_geog, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radius)
            )
            """,
            new MapSqlParameterSource()
                .addValue("pickupPointId", pickupPointId)
                .addValue("lat", latitude)
                .addValue("lng", longitude)
                .addValue("radius", radiusMeters),
            Boolean.class
        );
        return Boolean.TRUE.equals(inside);
    }

    public Optional<GroupDeviationState> findDeviationState(UUID groupId, double latitude, double longitude) {
        var rows = jdbc.query(
            """
            SELECT rg.off_route_consecutive_count,
                   rg.deviation_alert_active,
                   CASE
                       WHEN rs.route_geom IS NOT NULL THEN
                           ST_Distance(
                               rs.route_geom::geography,
                               ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography
                           )
                       ELSE NULL
                   END AS distance_from_route_m
            FROM ride_groups rg
            LEFT JOIN route_snapshots rs ON rs.id = rg.route_snapshot_id
            WHERE rg.id = :groupId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("lat", latitude)
                .addValue("lng", longitude),
            (rs, rowNum) -> new GroupDeviationState(
                rs.getInt("off_route_consecutive_count"),
                rs.getBoolean("deviation_alert_active"),
                rs.getObject("distance_from_route_m", Double.class)
            )
        );
        return rows.stream().findFirst();
    }

    public void updateDeviationState(UUID groupId, int consecutiveCount, boolean alertActive) {
        jdbc.update(
            """
            UPDATE ride_groups
            SET off_route_consecutive_count = :count,
                deviation_alert_active = :active,
                updated_at = now()
            WHERE id = :groupId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("count", consecutiveCount)
                .addValue("active", alertActive)
        );
    }

    public void dismissDeviationAlert(UUID groupId) {
        jdbc.update(
            """
            UPDATE ride_groups
            SET off_route_consecutive_count = 0,
                deviation_alert_active = FALSE,
                deviation_dismissed_at = now(),
                updated_at = now()
            WHERE id = :groupId
            """,
            new MapSqlParameterSource("groupId", groupId)
        );
    }

    public List<MemberLatestPingRow> findLatestByGroup(UUID groupId) {
        return jdbc.query(
            """
            SELECT DISTINCT ON (rgm.student_id)
                   rgm.student_id,
                   sp.display_name,
                   rgm.trip_role,
                   rgm.sharing_enabled,
                   ST_Y(lp.point_geog::geometry) AS lat,
                   ST_X(lp.point_geog::geometry) AS lng,
                   lp.accuracy_m,
                   lp.recorded_at
            FROM ride_group_members rgm
            JOIN student_profiles sp ON sp.student_id = rgm.student_id
            LEFT JOIN location_pings lp
                   ON lp.group_id = rgm.group_id
                  AND lp.student_id = rgm.student_id
                  AND lp.expires_at > now()
            WHERE rgm.group_id = :groupId
              AND rgm.member_status IN ('ACCEPTED', 'PICKED_UP')
            ORDER BY rgm.student_id, lp.recorded_at DESC NULLS LAST
            """,
            new MapSqlParameterSource("groupId", groupId),
            (rs, rowNum) -> new MemberLatestPingRow(
                UUID.fromString(rs.getString("student_id")),
                rs.getString("display_name"),
                rs.getString("trip_role"),
                rs.getBoolean("sharing_enabled"),
                rs.getObject("lat", Double.class),
                rs.getObject("lng", Double.class),
                rs.getObject("accuracy_m", Float.class),
                rs.getTimestamp("recorded_at") != null ? rs.getTimestamp("recorded_at").toInstant() : null
            )
        );
    }

    /**
     * Current group deviation streak and PostGIS distance from stored planned route geometry.
     */
    public record GroupDeviationState(
        int consecutiveOffRouteCount,
        boolean alertActive,
        Double distanceFromRouteMeters
    ) {
    }

    /**
     * Latest ping join row per active group member.
     */
    public record MemberLatestPingRow(
        UUID studentId,
        String displayName,
        String tripRole,
        boolean sharingEnabled,
        Double latitude,
        Double longitude,
        Float accuracyMeters,
        Instant recordedAt
    ) {
    }
}
