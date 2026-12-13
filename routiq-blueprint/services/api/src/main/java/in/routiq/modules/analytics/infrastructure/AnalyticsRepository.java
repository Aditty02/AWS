package in.routiq.modules.analytics.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL + PostGIS repository for privacy-filtered demand heatmaps and Green score aggregates.
 */
@Repository
public class AnalyticsRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public AnalyticsRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<DemandBucketRow> findDemandHeatmapBuckets(int minBucketCount) {
        return jdbc.query(
            """
            SELECT ST_Y(ST_SnapToGrid(origin_geog::geometry, 0.01)) AS cell_lat,
                   ST_X(ST_SnapToGrid(origin_geog::geometry, 0.01)) AS cell_lng,
                   date_trunc('hour', lower(time_window)) AS hour_bucket,
                   COUNT(*)::int AS request_count
            FROM ride_requests
            WHERE status IN ('ACTIVE', 'MATCHING', 'CONFIRMED')
            GROUP BY ST_SnapToGrid(origin_geog::geometry, 0.01), date_trunc('hour', lower(time_window))
            HAVING COUNT(*) >= :minBucketCount
            ORDER BY hour_bucket ASC, request_count DESC
            LIMIT 100
            """,
            new MapSqlParameterSource("minBucketCount", minBucketCount),
            (rs, rowNum) -> new DemandBucketRow(
                rs.getDouble("cell_lat"),
                rs.getDouble("cell_lng"),
                rs.getTimestamp("hour_bucket").toInstant(),
                rs.getInt("request_count")
            )
        );
    }

    public CompletedTripStats findStudentCompletedStats(UUID studentId) {
        return jdbc.queryForObject(
            """
            SELECT COUNT(DISTINCT rg.id)::int AS trip_count,
                   COALESCE(SUM(COALESCE(rs.distance_m, 0)), 0)::bigint AS total_distance_m
            FROM ride_groups rg
            JOIN ride_group_members rgm ON rgm.group_id = rg.id
            LEFT JOIN route_snapshots rs ON rs.id = rg.route_snapshot_id
            WHERE rg.status = 'COMPLETED'
              AND rgm.student_id = :studentId
              AND rgm.member_status IN ('ACCEPTED', 'PICKED_UP', 'DROPPED_OFF')
            """,
            new MapSqlParameterSource("studentId", studentId),
            (rs, rowNum) -> new CompletedTripStats(
                rs.getInt("trip_count"),
                rs.getLong("total_distance_m")
            )
        );
    }

    public CompletedTripStats findCampusCompletedStats() {
        return jdbc.queryForObject(
            """
            SELECT COUNT(DISTINCT rg.id)::int AS trip_count,
                   COALESCE(SUM(COALESCE(rs.distance_m, 0) * GREATEST(1, rider_counts.rider_legs)), 0)::bigint AS total_distance_m
            FROM ride_groups rg
            LEFT JOIN route_snapshots rs ON rs.id = rg.route_snapshot_id
            LEFT JOIN (
                SELECT group_id, COUNT(*)::int AS rider_legs
                FROM ride_group_members
                WHERE trip_role = 'RIDER'
                  AND member_status IN ('ACCEPTED', 'PICKED_UP', 'DROPPED_OFF')
                GROUP BY group_id
            ) rider_counts ON rider_counts.group_id = rg.id
            WHERE rg.status = 'COMPLETED'
            """,
            new MapSqlParameterSource(),
            (rs, rowNum) -> new CompletedTripStats(
                rs.getInt("trip_count"),
                rs.getLong("total_distance_m")
            )
        );
    }

    /**
     * Privacy-filtered coarse grid demand cell.
     */
    public record DemandBucketRow(
        double cellLat,
        double cellLng,
        Instant hourBucket,
        int requestCount
    ) {
    }

    /**
     * Aggregated completed trip count and route distance.
     */
    public record CompletedTripStats(int completedTrips, long totalDistanceMeters) {
    }
}
