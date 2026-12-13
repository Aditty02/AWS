package in.routiq.modules.rides.infrastructure;

import in.routiq.modules.rides.domain.RideGroupDetail;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL repository for confirmed ride groups, trip state transitions, and route snapshots.
 */
@Repository
public class RideGroupRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public RideGroupRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isActiveMember(UUID groupId, UUID studentId) {
        Boolean exists = jdbc.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM ride_group_members
                WHERE group_id = :groupId
                  AND student_id = :studentId
                  AND member_status IN ('ACCEPTED', 'PICKED_UP', 'DROPPED_OFF')
            )
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId),
            Boolean.class
        );
        return Boolean.TRUE.equals(exists);
    }

    public Optional<RideGroupDetail> findDetailById(UUID groupId) {
        var headers = jdbc.query(
            """
            SELECT rg.id,
                   rg.offer_id,
                   rg.route_snapshot_id,
                   rg.status,
                   ro.origin_label,
                   ro.destination_label,
                   ST_Y(ro.origin_geog::geometry) AS origin_lat,
                   ST_X(ro.origin_geog::geometry) AS origin_lng,
                   ST_Y(ro.destination_geog::geometry) AS dest_lat,
                   ST_X(ro.destination_geog::geometry) AS dest_lng,
                   lower(ro.departure_window) AS dep_start,
                   upper(ro.departure_window) AS dep_end,
                   rg.locked_fare_policy::text AS locked_fare_policy,
                   rg.deviation_alert_active,
                   rg.started_at,
                   rg.completed_at,
                   rg.created_at
            FROM ride_groups rg
            JOIN ride_offers ro ON ro.id = rg.offer_id
            WHERE rg.id = :groupId
            """,
            new MapSqlParameterSource("groupId", groupId),
            (rs, rowNum) -> new GroupHeaderRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("offer_id")),
                rs.getString("route_snapshot_id") != null ? UUID.fromString(rs.getString("route_snapshot_id")) : null,
                rs.getString("status"),
                rs.getString("origin_label"),
                rs.getString("destination_label"),
                rs.getDouble("origin_lat"),
                rs.getDouble("origin_lng"),
                rs.getDouble("dest_lat"),
                rs.getDouble("dest_lng"),
                rs.getTimestamp("dep_start").toInstant(),
                rs.getTimestamp("dep_end").toInstant(),
                rs.getString("locked_fare_policy"),
                rs.getBoolean("deviation_alert_active"),
                rs.getTimestamp("started_at") != null ? rs.getTimestamp("started_at").toInstant() : null,
                rs.getTimestamp("completed_at") != null ? rs.getTimestamp("completed_at").toInstant() : null,
                rs.getTimestamp("created_at").toInstant()
            )
        );
        if (headers.isEmpty()) {
            return Optional.empty();
        }
        var header = headers.getFirst();
        List<RideGroupDetail.RideGroupMemberView> members = findMembers(groupId);
        return Optional.of(new RideGroupDetail(
            header.id(),
            header.offerId(),
            header.routeSnapshotId(),
            header.status(),
            header.originLabel(),
            header.destinationLabel(),
            header.originLat(),
            header.originLng(),
            header.destLat(),
            header.destLng(),
            header.departureStart(),
            header.departureEnd(),
            header.lockedFarePolicyJson(),
            header.deviationAlertActive(),
            header.startedAt(),
            header.completedAt(),
            header.createdAt(),
            members
        ));
    }

    public List<RideGroupDetail> findGroupsForStudent(UUID studentId) {
        List<UUID> ids = jdbc.query(
            """
            SELECT rg.id
            FROM ride_groups rg
            JOIN ride_group_members rgm ON rgm.group_id = rg.id
            WHERE rgm.student_id = :studentId
            ORDER BY rg.created_at DESC
            LIMIT 50
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );
        return ids.stream()
            .map(this::findDetailById)
            .flatMap(Optional::stream)
            .toList();
    }

    public List<RideGroupDetail.RideGroupMemberView> findMembers(UUID groupId) {
        return jdbc.query(
            """
            SELECT rgm.id,
                   rgm.student_id,
                   sp.display_name,
                   rgm.trip_role,
                   rgm.seats_reserved,
                   rgm.pickup_point_id,
                   rgm.member_status,
                   rgm.sharing_enabled,
                   rgm.picked_up_at,
                   rgm.dropped_off_at
            FROM ride_group_members rgm
            JOIN student_profiles sp ON sp.student_id = rgm.student_id
            WHERE rgm.group_id = :groupId
            ORDER BY CASE WHEN rgm.trip_role = 'DRIVER' THEN 0 ELSE 1 END, rgm.joined_at ASC
            """,
            new MapSqlParameterSource("groupId", groupId),
            (rs, rowNum) -> new RideGroupDetail.RideGroupMemberView(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("display_name"),
                rs.getString("trip_role"),
                rs.getInt("seats_reserved"),
                rs.getString("pickup_point_id") != null ? UUID.fromString(rs.getString("pickup_point_id")) : null,
                rs.getString("member_status"),
                rs.getBoolean("sharing_enabled"),
                rs.getTimestamp("picked_up_at") != null ? rs.getTimestamp("picked_up_at").toInstant() : null,
                rs.getTimestamp("dropped_off_at") != null ? rs.getTimestamp("dropped_off_at").toInstant() : null
            )
        );
    }

    public Optional<LockedGroupRow> lockGroupForUpdate(UUID groupId) {
        var rows = jdbc.query(
            """
            SELECT id, offer_id, status
            FROM ride_groups
            WHERE id = :groupId
            FOR UPDATE
            """,
            new MapSqlParameterSource("groupId", groupId),
            (rs, rowNum) -> new LockedGroupRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("offer_id")),
                rs.getString("status")
            )
        );
        return rows.stream().findFirst();
    }

    public void updateGroupStatus(UUID groupId, String status, Instant startedAt, Instant completedAt) {
        jdbc.update(
            """
            UPDATE ride_groups
            SET status = :status,
                started_at = COALESCE(:startedAt, started_at),
                completed_at = COALESCE(:completedAt, completed_at),
                updated_at = now()
            WHERE id = :groupId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("status", status)
                .addValue("startedAt", startedAt != null ? Timestamp.from(startedAt) : null)
                .addValue("completedAt", completedAt != null ? Timestamp.from(completedAt) : null)
        );
    }

    public void updateOfferStatus(UUID offerId, String status, int seatsDelta) {
        jdbc.update(
            """
            UPDATE ride_offers
            SET status = :status,
                seats_available = LEAST(seats_total, seats_available + :seatsDelta),
                updated_at = now()
            WHERE id = :offerId
            """,
            new MapSqlParameterSource()
                .addValue("offerId", offerId)
                .addValue("status", status)
                .addValue("seatsDelta", seatsDelta)
        );
    }

    public void updateMemberStatus(UUID groupId, UUID memberId, String newStatus, Instant pickedUpAt, Instant droppedOffAt) {
        jdbc.update(
            """
            UPDATE ride_group_members
            SET member_status = :status,
                picked_up_at = COALESCE(:pickedUpAt, picked_up_at),
                dropped_off_at = COALESCE(:droppedOffAt, dropped_off_at),
                sharing_enabled = CASE WHEN :status IN ('CANCELLED', 'NO_SHOW', 'DROPPED_OFF') THEN FALSE ELSE sharing_enabled END,
                updated_at = now()
            WHERE id = :memberId AND group_id = :groupId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("memberId", memberId)
                .addValue("status", newStatus)
                .addValue("pickedUpAt", pickedUpAt != null ? Timestamp.from(pickedUpAt) : null)
                .addValue("droppedOffAt", droppedOffAt != null ? Timestamp.from(droppedOffAt) : null)
        );
    }

    public void cancelAllGroupMembers(UUID groupId) {
        jdbc.update(
            """
            UPDATE ride_group_members
            SET member_status = 'CANCELLED',
                sharing_enabled = FALSE,
                updated_at = now()
            WHERE group_id = :groupId
              AND member_status IN ('REQUESTED', 'ACCEPTED')
            """,
            new MapSqlParameterSource("groupId", groupId)
        );
    }

    public void disableAllSharing(UUID groupId) {
        jdbc.update(
            """
            UPDATE ride_group_members
            SET sharing_enabled = FALSE,
                updated_at = now()
            WHERE group_id = :groupId
            """,
            new MapSqlParameterSource("groupId", groupId)
        );
    }

    public void setMemberSharingEnabled(UUID groupId, UUID studentId, boolean enabled) {
        jdbc.update(
            """
            UPDATE ride_group_members
            SET sharing_enabled = :enabled,
                updated_at = now()
            WHERE group_id = :groupId AND student_id = :studentId
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("studentId", studentId)
                .addValue("enabled", enabled)
        );
    }

    public Optional<RouteSnapshotRow> findRouteSnapshot(UUID snapshotId) {
        if (snapshotId == null) {
            return Optional.empty();
        }
        var rows = jdbc.query(
            """
            SELECT id, provider, profile, distance_m, duration_s, ST_AsGeoJSON(route_geom) AS geojson, fetched_at
            FROM route_snapshots
            WHERE id = :id
            """,
            new MapSqlParameterSource("id", snapshotId),
            (rs, rowNum) -> new RouteSnapshotRow(
                UUID.fromString(rs.getString("id")),
                rs.getString("provider"),
                rs.getString("profile"),
                rs.getInt("distance_m"),
                rs.getInt("duration_s"),
                rs.getString("geojson"),
                rs.getTimestamp("fetched_at").toInstant()
            )
        );
        return rows.stream().findFirst();
    }

    public Optional<GroupVehicleSummary> findVehicleSummary(UUID groupId) {
        var rows = jdbc.query(
            """
            SELECT v.vehicle_type, v.wheeler_count, v.make_model, v.color, v.registration_last4
            FROM ride_groups rg
            JOIN ride_offers ro ON ro.id = rg.offer_id
            JOIN vehicles v ON v.id = ro.vehicle_id
            WHERE rg.id = :groupId
            """,
            new MapSqlParameterSource("groupId", groupId),
            (rs, rowNum) -> new GroupVehicleSummary(
                rs.getString("vehicle_type"),
                rs.getInt("wheeler_count"),
                rs.getString("make_model"),
                rs.getString("color"),
                rs.getString("registration_last4")
            )
        );
        return rows.stream().findFirst();
    }

    public void appendRideEvent(UUID groupId, String eventType, String payloadJson, UUID actorStudentId) {
        jdbc.update(
            """
            INSERT INTO ride_events (aggregate_id, event_type, payload, actor_student_id)
            VALUES (:groupId, :eventType, CAST(:payload AS jsonb), :actorId)
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("eventType", eventType)
                .addValue("payload", payloadJson == null || payloadJson.isBlank() ? "{}" : payloadJson)
                .addValue("actorId", actorStudentId)
        );
    }

    /**
     * Safe vehicle descriptor used for pickup identification and no-smartphone trip passes.
     */
    public record GroupVehicleSummary(
        String vehicleType,
        int wheelerCount,
        String makeModel,
        String color,
        String registrationLast4
    ) {
    }

    private record GroupHeaderRow(
        UUID id,
        UUID offerId,
        UUID routeSnapshotId,
        String status,
        String originLabel,
        String destinationLabel,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        Instant departureStart,
        Instant departureEnd,
        String lockedFarePolicyJson,
        boolean deviationAlertActive,
        Instant startedAt,
        Instant completedAt,
        Instant createdAt
    ) {
    }

    /**
     * Row-locked ride group record.
     */
    public record LockedGroupRow(UUID id, UUID offerId, String status) {
    }

    /**
     * Stored road-network route snapshot projection.
     */
    public record RouteSnapshotRow(
        UUID id,
        String provider,
        String profile,
        int distanceMeters,
        int durationSeconds,
        String geoJsonLineString,
        Instant fetchedAt
    ) {
    }
}
