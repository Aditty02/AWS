package in.routiq.modules.rides.infrastructure;

import in.routiq.modules.rides.domain.NearbyOfferCandidate;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.rides.domain.RideRequestRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL + PostGIS repository for ride offers, ride requests, and ride lifecycle events.
 */
@Repository
public class RideRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public RideRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public RideOfferRecord createPublishedOffer(
        UUID driverStudentId,
        UUID vehicleId,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        String originLabel,
        String destinationLabel,
        Instant departureStart,
        Instant departureEnd,
        int seatsTotal,
        int maxDetourSeconds,
        String groupPreference
    ) {
        var params = new MapSqlParameterSource()
            .addValue("driverId", driverStudentId)
            .addValue("vehicleId", vehicleId)
            .addValue("originLat", originLat)
            .addValue("originLng", originLng)
            .addValue("destLat", destLat)
            .addValue("destLng", destLng)
            .addValue("originLabel", originLabel)
            .addValue("destLabel", destinationLabel)
            .addValue("depStart", Timestamp.from(departureStart))
            .addValue("depEnd", Timestamp.from(departureEnd))
            .addValue("seatsTotal", seatsTotal)
            .addValue("maxDetourSeconds", maxDetourSeconds)
            .addValue("groupPref", groupPreference);

        UUID id = jdbc.queryForObject(
            """
            INSERT INTO ride_offers (
                driver_student_id, vehicle_id, origin_geog, destination_geog,
                origin_label, destination_label, departure_window,
                seats_total, seats_available, max_detour_seconds, group_preference, status
            )
            VALUES (
                :driverId,
                :vehicleId,
                ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography,
                ST_SetSRID(ST_MakePoint(:destLng, :destLat), 4326)::geography,
                :originLabel,
                :destLabel,
                tstzrange(:depStart, :depEnd, '[]'),
                :seatsTotal,
                :seatsTotal,
                :maxDetourSeconds,
                :groupPref,
                'PUBLISHED'
            )
            RETURNING id
            """,
            params,
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );

        return findOfferById(id).orElseThrow();
    }

    public Optional<RideOfferRecord> findOfferById(UUID offerId) {
        var rows = jdbc.query(
            """
            SELECT ro.id,
                   ro.driver_student_id,
                   sp.display_name AS driver_display_name,
                   ro.vehicle_id,
                   ST_Y(ro.origin_geog::geometry) AS origin_lat,
                   ST_X(ro.origin_geog::geometry) AS origin_lng,
                   ST_Y(ro.destination_geog::geometry) AS dest_lat,
                   ST_X(ro.destination_geog::geometry) AS dest_lng,
                   ro.origin_label,
                   ro.destination_label,
                   lower(ro.departure_window) AS departure_start,
                   upper(ro.departure_window) AS departure_end,
                   ro.seats_total,
                   ro.seats_available,
                   ro.max_detour_seconds,
                   ro.group_preference,
                   ro.status,
                   ro.created_at
            FROM ride_offers ro
            JOIN student_profiles sp ON sp.student_id = ro.driver_student_id
            WHERE ro.id = :id
            """,
            new MapSqlParameterSource("id", offerId),
            (rs, rowNum) -> mapOffer(rs)
        );
        return rows.stream().findFirst();
    }

    public List<RideOfferRecord> findOffersByDriver(UUID driverStudentId) {
        return jdbc.query(
            """
            SELECT ro.id,
                   ro.driver_student_id,
                   sp.display_name AS driver_display_name,
                   ro.vehicle_id,
                   ST_Y(ro.origin_geog::geometry) AS origin_lat,
                   ST_X(ro.origin_geog::geometry) AS origin_lng,
                   ST_Y(ro.destination_geog::geometry) AS dest_lat,
                   ST_X(ro.destination_geog::geometry) AS dest_lng,
                   ro.origin_label,
                   ro.destination_label,
                   lower(ro.departure_window) AS departure_start,
                   upper(ro.departure_window) AS departure_end,
                   ro.seats_total,
                   ro.seats_available,
                   ro.max_detour_seconds,
                   ro.group_preference,
                   ro.status,
                   ro.created_at
            FROM ride_offers ro
            JOIN student_profiles sp ON sp.student_id = ro.driver_student_id
            WHERE ro.driver_student_id = :driverId
            ORDER BY lower(ro.departure_window) DESC
            LIMIT 50
            """,
            new MapSqlParameterSource("driverId", driverStudentId),
            (rs, rowNum) -> mapOffer(rs)
        );
    }

    public List<NearbyOfferCandidate> findNearbyPublishedOffers(
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        Instant windowStart,
        Instant windowEnd,
        double radiusMeters,
        int seatsNeeded,
        UUID excludeDriverId
    ) {
        var params = new MapSqlParameterSource()
            .addValue("originLat", originLat)
            .addValue("originLng", originLng)
            .addValue("destLat", destLat)
            .addValue("destLng", destLng)
            .addValue("winStart", Timestamp.from(windowStart))
            .addValue("winEnd", Timestamp.from(windowEnd))
            .addValue("radius", radiusMeters)
            .addValue("seatsNeeded", seatsNeeded)
            .addValue("excludeDriverId", excludeDriverId);

        return jdbc.query(
            """
            SELECT ro.id,
                   ro.driver_student_id,
                   sp.display_name AS driver_display_name,
                   ro.vehicle_id,
                   ST_Y(ro.origin_geog::geometry) AS origin_lat,
                   ST_X(ro.origin_geog::geometry) AS origin_lng,
                   ST_Y(ro.destination_geog::geometry) AS dest_lat,
                   ST_X(ro.destination_geog::geometry) AS dest_lng,
                   ro.origin_label,
                   ro.destination_label,
                   lower(ro.departure_window) AS departure_start,
                   upper(ro.departure_window) AS departure_end,
                   ro.seats_total,
                   ro.seats_available,
                   ro.max_detour_seconds,
                   ro.group_preference,
                   ro.status,
                   ro.created_at,
                   ST_Distance(ro.origin_geog, ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography) AS origin_prox_m,
                   ST_Distance(ro.destination_geog, ST_SetSRID(ST_MakePoint(:destLng, :destLat), 4326)::geography) AS dest_prox_m
            FROM ride_offers ro
            JOIN student_profiles sp ON sp.student_id = ro.driver_student_id
            WHERE ro.status = 'PUBLISHED'
              AND ro.seats_available >= :seatsNeeded
              AND ro.driver_student_id <> :excludeDriverId
              AND ro.departure_window && tstzrange(:winStart, :winEnd, '[]')
              AND ST_DWithin(ro.origin_geog, ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography, :radius)
              AND ST_DWithin(ro.destination_geog, ST_SetSRID(ST_MakePoint(:destLng, :destLat), 4326)::geography, :radius)
            ORDER BY lower(ro.departure_window) ASC, origin_prox_m ASC
            LIMIT 50
            """,
            params,
            (rs, rowNum) -> new NearbyOfferCandidate(
                mapOffer(rs),
                rs.getDouble("origin_prox_m"),
                rs.getDouble("dest_prox_m")
            )
        );
    }

    public RideRequestRecord createActiveRequest(
        UUID riderStudentId,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        String originLabel,
        String destinationLabel,
        Instant windowStart,
        Instant windowEnd,
        int seatsNeeded,
        int maxWalkMeters
    ) {
        var params = new MapSqlParameterSource()
            .addValue("riderId", riderStudentId)
            .addValue("originLat", originLat)
            .addValue("originLng", originLng)
            .addValue("destLat", destLat)
            .addValue("destLng", destLng)
            .addValue("originLabel", originLabel)
            .addValue("destLabel", destinationLabel)
            .addValue("winStart", Timestamp.from(windowStart))
            .addValue("winEnd", Timestamp.from(windowEnd))
            .addValue("seatsNeeded", seatsNeeded)
            .addValue("maxWalk", maxWalkMeters);

        return jdbc.queryForObject(
            """
            INSERT INTO ride_requests (
                rider_student_id, origin_geog, destination_geog,
                origin_label, destination_label, time_window,
                seats_needed, max_walk_meters, status
            )
            VALUES (
                :riderId,
                ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography,
                ST_SetSRID(ST_MakePoint(:destLng, :destLat), 4326)::geography,
                :originLabel,
                :destLabel,
                tstzrange(:winStart, :winEnd, '[]'),
                :seatsNeeded,
                :maxWalk,
                'ACTIVE'
            )
            RETURNING id, rider_student_id,
                      ST_Y(origin_geog::geometry) AS origin_lat,
                      ST_X(origin_geog::geometry) AS origin_lng,
                      ST_Y(destination_geog::geometry) AS dest_lat,
                      ST_X(destination_geog::geometry) AS dest_lng,
                      origin_label, destination_label,
                      lower(time_window) AS win_start,
                      upper(time_window) AS win_end,
                      seats_needed, max_walk_meters, status, created_at
            """,
            params,
            (rs, rowNum) -> mapRequest(rs)
        );
    }

    public Optional<RideRequestRecord> findRequestById(UUID requestId) {
        var rows = jdbc.query(
            """
            SELECT id, rider_student_id,
                   ST_Y(origin_geog::geometry) AS origin_lat,
                   ST_X(origin_geog::geometry) AS origin_lng,
                   ST_Y(destination_geog::geometry) AS dest_lat,
                   ST_X(destination_geog::geometry) AS dest_lng,
                   origin_label, destination_label,
                   lower(time_window) AS win_start,
                   upper(time_window) AS win_end,
                   seats_needed, max_walk_meters, status, created_at
            FROM ride_requests
            WHERE id = :id
            """,
            new MapSqlParameterSource("id", requestId),
            (rs, rowNum) -> mapRequest(rs)
        );
        return rows.stream().findFirst();
    }

    public List<RideRequestRecord> findRequestsByRider(UUID riderStudentId) {
        return jdbc.query(
            """
            SELECT id, rider_student_id,
                   ST_Y(origin_geog::geometry) AS origin_lat,
                   ST_X(origin_geog::geometry) AS origin_lng,
                   ST_Y(destination_geog::geometry) AS dest_lat,
                   ST_X(destination_geog::geometry) AS dest_lng,
                   origin_label, destination_label,
                   lower(time_window) AS win_start,
                   upper(time_window) AS win_end,
                   seats_needed, max_walk_meters, status, created_at
            FROM ride_requests
            WHERE rider_student_id = :riderId
            ORDER BY lower(time_window) DESC
            LIMIT 50
            """,
            new MapSqlParameterSource("riderId", riderStudentId),
            (rs, rowNum) -> mapRequest(rs)
        );
    }

    public void appendRideEvent(UUID aggregateId, String eventType, String payloadJson, UUID actorStudentId) {
        jdbc.update(
            """
            INSERT INTO ride_events (aggregate_id, event_type, payload, actor_student_id)
            VALUES (:aggregateId, :eventType, CAST(:payload AS jsonb), :actorId)
            """,
            new MapSqlParameterSource()
                .addValue("aggregateId", aggregateId)
                .addValue("eventType", eventType)
                .addValue("payload", payloadJson)
                .addValue("actorId", actorStudentId)
        );
    }

    private RideOfferRecord mapOffer(ResultSet rs) throws SQLException {
        return new RideOfferRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("driver_student_id")),
            rs.getString("driver_display_name"),
            UUID.fromString(rs.getString("vehicle_id")),
            rs.getDouble("origin_lat"),
            rs.getDouble("origin_lng"),
            rs.getDouble("dest_lat"),
            rs.getDouble("dest_lng"),
            rs.getString("origin_label"),
            rs.getString("destination_label"),
            rs.getTimestamp("departure_start").toInstant(),
            rs.getTimestamp("departure_end").toInstant(),
            rs.getInt("seats_total"),
            rs.getInt("seats_available"),
            rs.getInt("max_detour_seconds"),
            rs.getString("group_preference"),
            rs.getString("status"),
            rs.getTimestamp("created_at").toInstant()
        );
    }

    private RideRequestRecord mapRequest(ResultSet rs) throws SQLException {
        return new RideRequestRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("rider_student_id")),
            rs.getDouble("origin_lat"),
            rs.getDouble("origin_lng"),
            rs.getDouble("dest_lat"),
            rs.getDouble("dest_lng"),
            rs.getString("origin_label"),
            rs.getString("destination_label"),
            rs.getTimestamp("win_start").toInstant(),
            rs.getTimestamp("win_end").toInstant(),
            rs.getInt("seats_needed"),
            rs.getInt("max_walk_meters"),
            rs.getString("status"),
            rs.getTimestamp("created_at").toInstant()
        );
    }
}
