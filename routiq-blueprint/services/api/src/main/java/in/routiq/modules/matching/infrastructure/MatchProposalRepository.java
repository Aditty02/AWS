package in.routiq.modules.matching.infrastructure;

import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.navigation.domain.RoutingProvider;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL + PostGIS repository for match proposals, route snapshots, and locked group confirmation.
 */
@Repository
public class MatchProposalRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public MatchProposalRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<RequestCandidateRow> findCandidateRequestsForOffer(
        UUID offerId,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        Instant windowStart,
        Instant windowEnd,
        double searchRadiusMeters,
        int maxSeatsAvailable,
        UUID driverStudentId
    ) {
        var params = new MapSqlParameterSource()
            .addValue("offerId", offerId)
            .addValue("originLat", originLat)
            .addValue("originLng", originLng)
            .addValue("destLat", destLat)
            .addValue("destLng", destLng)
            .addValue("winStart", Timestamp.from(windowStart))
            .addValue("winEnd", Timestamp.from(windowEnd))
            .addValue("radius", searchRadiusMeters)
            .addValue("maxSeats", maxSeatsAvailable)
            .addValue("driverId", driverStudentId);

        return jdbc.query(
            """
            SELECT rr.id,
                   rr.rider_student_id,
                   sp.group_preference AS rider_group_pref,
                   COALESCE(rr.preferred_wheeler_count, sp.preferred_wheeler_count) AS preferred_wheeler_count,
                   ST_Y(rr.origin_geog::geometry) AS origin_lat,
                   ST_X(rr.origin_geog::geometry) AS origin_lng,
                   ST_Y(rr.destination_geog::geometry) AS dest_lat,
                   ST_X(rr.destination_geog::geometry) AS dest_lng,
                   lower(rr.time_window) AS win_start,
                   upper(rr.time_window) AS win_end,
                   rr.seats_needed,
                   rr.max_walk_meters,
                   rr.status,
                   ST_Distance(rr.origin_geog, ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography) AS origin_dist_m
            FROM ride_requests rr
            JOIN student_profiles sp ON sp.student_id = rr.rider_student_id
            WHERE rr.status = 'ACTIVE'
              AND rr.seats_needed <= :maxSeats
              AND rr.rider_student_id <> :driverId
              AND rr.time_window && tstzrange(:winStart, :winEnd, '[]')
              AND ST_DWithin(rr.origin_geog, ST_SetSRID(ST_MakePoint(:originLng, :originLat), 4326)::geography, :radius)
              AND ST_DWithin(rr.destination_geog, ST_SetSRID(ST_MakePoint(:destLng, :destLat), 4326)::geography, :radius)
              AND NOT EXISTS (
                  SELECT 1 FROM blocks b
                  WHERE (b.blocker_student_id = :driverId AND b.blocked_student_id = rr.rider_student_id)
                     OR (b.blocker_student_id = rr.rider_student_id AND b.blocked_student_id = :driverId)
              )
            ORDER BY origin_dist_m ASC
            LIMIT 25
            """,
            params,
            (rs, rowNum) -> new RequestCandidateRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("rider_student_id")),
                rs.getString("rider_group_pref"),
                rs.getObject("preferred_wheeler_count", Integer.class),
                rs.getDouble("origin_lat"),
                rs.getDouble("origin_lng"),
                rs.getDouble("dest_lat"),
                rs.getDouble("dest_lng"),
                rs.getTimestamp("win_start").toInstant(),
                rs.getTimestamp("win_end").toInstant(),
                rs.getInt("seats_needed"),
                rs.getInt("max_walk_meters"),
                rs.getString("status"),
                (int) Math.round(rs.getDouble("origin_dist_m"))
            )
        );
    }

    public UUID insertRouteSnapshot(RoutingProvider.RouteResult route, Instant fetchedAt) {
        String wkt = "LINESTRING(" + route.geometry().stream()
            .map(p -> p.longitude() + " " + p.latitude())
            .collect(Collectors.joining(", ")) + ")";

        return jdbc.queryForObject(
            """
            INSERT INTO route_snapshots (provider, profile, route_geom, distance_m, duration_s, fetched_at, provider_payload_hash)
            VALUES (:provider, :profile, ST_GeomFromText(:wkt, 4326), :distM, :durS, :fetchedAt, :hash)
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("provider", route.provider())
                .addValue("profile", route.profile())
                .addValue("wkt", wkt)
                .addValue("distM", (int) route.distanceMeters())
                .addValue("durS", (int) route.durationSeconds())
                .addValue("fetchedAt", Timestamp.from(fetchedAt))
                .addValue("hash", route.payloadHash()),
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );
    }

    public MatchProposalRecord upsertProposal(
        UUID offerId,
        UUID requestId,
        UUID pickupPointId,
        UUID routeSnapshotId,
        double score,
        String explanationJson,
        int detourSeconds,
        int walkMeters,
        Integer estimatedCostCapInr,
        Instant expiresAt
    ) {
        UUID id = jdbc.queryForObject(
            """
            INSERT INTO match_proposals (
                offer_id, request_id, pickup_point_id, route_snapshot_id,
                score, explanation, detour_seconds, walk_meters, estimated_cost_cap_inr, expires_at, status
            )
            VALUES (
                :offerId, :requestId, :pickupPointId, :routeSnapshotId,
                :score, CAST(:explanation AS jsonb), :detourSeconds, :walkMeters, :costCap, :expiresAt, 'PROPOSED'
            )
            ON CONFLICT (offer_id, request_id)
                WHERE status IN ('PROPOSED', 'ACCEPTED_BY_DRIVER', 'ACCEPTED_BY_RIDERS')
            DO UPDATE SET
                score = EXCLUDED.score,
                explanation = EXCLUDED.explanation,
                detour_seconds = EXCLUDED.detour_seconds,
                walk_meters = EXCLUDED.walk_meters,
                estimated_cost_cap_inr = EXCLUDED.estimated_cost_cap_inr,
                route_snapshot_id = COALESCE(EXCLUDED.route_snapshot_id, match_proposals.route_snapshot_id),
                expires_at = EXCLUDED.expires_at,
                updated_at = now()
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("offerId", offerId)
                .addValue("requestId", requestId)
                .addValue("pickupPointId", pickupPointId)
                .addValue("routeSnapshotId", routeSnapshotId)
                .addValue("score", score)
                .addValue("explanation", explanationJson)
                .addValue("detourSeconds", detourSeconds)
                .addValue("walkMeters", walkMeters)
                .addValue("costCap", estimatedCostCapInr)
                .addValue("expiresAt", Timestamp.from(expiresAt)),
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );
        return findById(id).orElseThrow();
    }

    public Optional<MatchProposalRecord> findById(UUID proposalId) {
        var rows = jdbc.query(
            BASE_SELECT + " WHERE mp.id = :id",
            new MapSqlParameterSource("id", proposalId),
            (rs, rowNum) -> mapProposal(rs)
        );
        return rows.stream().findFirst();
    }

    public Optional<MatchProposalRecord> findByIdForUpdate(UUID proposalId) {
        var rows = jdbc.query(
            BASE_SELECT + " WHERE mp.id = :id FOR UPDATE OF mp",
            new MapSqlParameterSource("id", proposalId),
            (rs, rowNum) -> mapProposal(rs)
        );
        return rows.stream().findFirst();
    }

    public List<MatchProposalRecord> findByParticipant(UUID studentId) {
        return jdbc.query(
            BASE_SELECT + """
             WHERE ro.driver_student_id = :studentId OR rr.rider_student_id = :studentId
             ORDER BY mp.created_at DESC
             LIMIT 50
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> mapProposal(rs)
        );
    }

    public LockedOffer lockOfferForUpdate(UUID offerId) {
        return jdbc.queryForObject(
            """
            SELECT id, driver_student_id, seats_total, seats_available, status, route_snapshot_id
            FROM ride_offers
            WHERE id = :offerId
            FOR UPDATE
            """,
            new MapSqlParameterSource("offerId", offerId),
            (rs, rowNum) -> new LockedOffer(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("driver_student_id")),
                rs.getInt("seats_total"),
                rs.getInt("seats_available"),
                rs.getString("status"),
                rs.getString("route_snapshot_id") != null ? UUID.fromString(rs.getString("route_snapshot_id")) : null
            )
        );
    }

    public LockedRequest lockRequestForUpdate(UUID requestId) {
        return jdbc.queryForObject(
            """
            SELECT id, rider_student_id, seats_needed, status
            FROM ride_requests
            WHERE id = :requestId
            FOR UPDATE
            """,
            new MapSqlParameterSource("requestId", requestId),
            (rs, rowNum) -> new LockedRequest(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("rider_student_id")),
                rs.getInt("seats_needed"),
                rs.getString("status")
            )
        );
    }

    public void updateProposalAcceptance(
        UUID proposalId,
        Instant driverAcceptedAt,
        Instant riderAcceptedAt,
        String newStatus
    ) {
        jdbc.update(
            """
            UPDATE match_proposals
            SET driver_accepted_at = :driverAcc,
                rider_accepted_at = :riderAcc,
                status = :status,
                updated_at = now()
            WHERE id = :id
            """,
            new MapSqlParameterSource()
                .addValue("id", proposalId)
                .addValue("driverAcc", driverAcceptedAt != null ? Timestamp.from(driverAcceptedAt) : null)
                .addValue("riderAcc", riderAcceptedAt != null ? Timestamp.from(riderAcceptedAt) : null)
                .addValue("status", newStatus)
        );
    }

    public UUID confirmOfferAndCreateOrJoinGroup(
        LockedOffer offer,
        LockedRequest request,
        UUID pickupPointId,
        UUID routeSnapshotId,
        String lockedFarePolicyJson,
        Instant acceptedAt
    ) {
        int updatedSeats = jdbc.update(
            """
            UPDATE ride_offers
            SET seats_available = seats_available - :seatsNeeded,
                status = 'CONFIRMED',
                updated_at = now()
            WHERE id = :offerId
              AND seats_available >= :seatsNeeded
            """,
            new MapSqlParameterSource()
                .addValue("offerId", offer.id())
                .addValue("seatsNeeded", request.seatsNeeded())
        );
        if (updatedSeats == 0) {
            throw new IllegalStateException("SEAT_CAPACITY_REACHED");
        }

        jdbc.update(
            """
            UPDATE ride_requests
            SET status = 'CONFIRMED', updated_at = now()
            WHERE id = :requestId
            """,
            new MapSqlParameterSource("requestId", request.id())
        );

        UUID effectiveSnapshot = routeSnapshotId != null ? routeSnapshotId : offer.routeSnapshotId();
        UUID groupId = jdbc.queryForObject(
            """
            INSERT INTO ride_groups (offer_id, route_snapshot_id, locked_fare_policy, status)
            VALUES (:offerId, :snapshotId, CAST(:farePolicy AS jsonb), 'CONFIRMED')
            ON CONFLICT (offer_id) DO UPDATE SET
                route_snapshot_id = COALESCE(ride_groups.route_snapshot_id, EXCLUDED.route_snapshot_id),
                locked_fare_policy = COALESCE(ride_groups.locked_fare_policy, EXCLUDED.locked_fare_policy),
                updated_at = now()
            RETURNING id
            """,
            new MapSqlParameterSource()
                .addValue("offerId", offer.id())
                .addValue("snapshotId", effectiveSnapshot)
                .addValue("farePolicy", lockedFarePolicyJson),
            (rs, rowNum) -> UUID.fromString(rs.getString("id"))
        );

        jdbc.update(
            """
            INSERT INTO ride_group_members (group_id, student_id, trip_role, seats_reserved, member_status, consent_accepted_at)
            VALUES (:groupId, :driverId, 'DRIVER', 0, 'ACCEPTED', :acceptedAt)
            ON CONFLICT (group_id, student_id) DO NOTHING
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("driverId", offer.driverStudentId())
                .addValue("acceptedAt", Timestamp.from(acceptedAt))
        );

        jdbc.update(
            """
            INSERT INTO ride_group_members (
                group_id, student_id, trip_role, seats_reserved, pickup_point_id, member_status, consent_accepted_at
            )
            VALUES (:groupId, :riderId, 'RIDER', :seatsNeeded, :pickupPointId, 'ACCEPTED', :acceptedAt)
            ON CONFLICT (group_id, student_id) DO UPDATE SET
                seats_reserved = EXCLUDED.seats_reserved,
                pickup_point_id = COALESCE(EXCLUDED.pickup_point_id, ride_group_members.pickup_point_id),
                member_status = 'ACCEPTED',
                consent_accepted_at = EXCLUDED.consent_accepted_at,
                updated_at = now()
            """,
            new MapSqlParameterSource()
                .addValue("groupId", groupId)
                .addValue("riderId", request.riderStudentId())
                .addValue("seatsNeeded", request.seatsNeeded())
                .addValue("pickupPointId", pickupPointId)
                .addValue("acceptedAt", Timestamp.from(acceptedAt))
        );

        return groupId;
    }

    public void updateProposalStatus(UUID proposalId, String status) {
        jdbc.update(
            """
            UPDATE match_proposals
            SET status = :status, updated_at = now()
            WHERE id = :id
            """,
            new MapSqlParameterSource()
                .addValue("id", proposalId)
                .addValue("status", status)
        );
    }

    private static final String BASE_SELECT = """
        SELECT mp.id,
               mp.offer_id,
               mp.request_id,
               ro.driver_student_id,
               rr.rider_student_id,
               dsp.display_name AS driver_display_name,
               rsp.display_name AS rider_display_name,
               ro.origin_label,
               ro.destination_label,
               mp.pickup_point_id,
               mp.route_snapshot_id,
               rg.id AS confirmed_group_id,
               mp.score,
               mp.explanation::text AS explanation_text,
               mp.detour_seconds,
               mp.walk_meters,
               mp.estimated_cost_cap_inr,
               mp.driver_accepted_at,
               mp.rider_accepted_at,
               mp.expires_at,
               mp.status,
               mp.created_at
        FROM match_proposals mp
        JOIN ride_offers ro ON ro.id = mp.offer_id
        JOIN ride_requests rr ON rr.id = mp.request_id
        JOIN student_profiles dsp ON dsp.student_id = ro.driver_student_id
        JOIN student_profiles rsp ON rsp.student_id = rr.rider_student_id
        LEFT JOIN ride_groups rg ON rg.offer_id = ro.id AND rg.status <> 'CANCELLED'
        """;

    private MatchProposalRecord mapProposal(ResultSet rs) throws SQLException {
        return new MatchProposalRecord(
            UUID.fromString(rs.getString("id")),
            UUID.fromString(rs.getString("offer_id")),
            UUID.fromString(rs.getString("request_id")),
            UUID.fromString(rs.getString("driver_student_id")),
            UUID.fromString(rs.getString("rider_student_id")),
            rs.getString("driver_display_name"),
            rs.getString("rider_display_name"),
            rs.getString("origin_label"),
            rs.getString("destination_label"),
            rs.getString("pickup_point_id") != null ? UUID.fromString(rs.getString("pickup_point_id")) : null,
            rs.getString("route_snapshot_id") != null ? UUID.fromString(rs.getString("route_snapshot_id")) : null,
            rs.getString("confirmed_group_id") != null ? UUID.fromString(rs.getString("confirmed_group_id")) : null,
            rs.getDouble("score"),
            rs.getString("explanation_text"),
            rs.getInt("detour_seconds"),
            rs.getInt("walk_meters"),
            rs.getObject("estimated_cost_cap_inr", Integer.class),
            rs.getTimestamp("driver_accepted_at") != null ? rs.getTimestamp("driver_accepted_at").toInstant() : null,
            rs.getTimestamp("rider_accepted_at") != null ? rs.getTimestamp("rider_accepted_at").toInstant() : null,
            rs.getTimestamp("expires_at").toInstant(),
            rs.getString("status"),
            rs.getTimestamp("created_at").toInstant()
        );
    }

    /**
     * PostGIS coarse-filtered request candidate.
     */
    public record RequestCandidateRow(
        UUID id,
        UUID riderStudentId,
        String riderGroupPreference,
        Integer preferredWheelerCount,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        Instant windowStart,
        Instant windowEnd,
        int seatsNeeded,
        int maxWalkMeters,
        String status,
        int coarseOriginDistanceMeters
    ) {
    }

    /**
     * Row-locked ride offer projection.
     */
    public record LockedOffer(
        UUID id,
        UUID driverStudentId,
        int seatsTotal,
        int seatsAvailable,
        String status,
        UUID routeSnapshotId
    ) {
    }

    /**
     * Row-locked ride request projection.
     */
    public record LockedRequest(
        UUID id,
        UUID riderStudentId,
        int seatsNeeded,
        String status
    ) {
    }
}
