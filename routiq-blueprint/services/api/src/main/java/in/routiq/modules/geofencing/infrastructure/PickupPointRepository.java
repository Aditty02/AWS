package in.routiq.modules.geofencing.infrastructure;

import in.routiq.modules.geofencing.domain.PickupPointRecord;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostGIS spatial repository for approved/curated pickup points.
 */
@Repository
public class PickupPointRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public PickupPointRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<PickupPointRecord> findNear(double latitude, double longitude, double radiusMeters, int limit) {
        var params = new MapSqlParameterSource()
            .addValue("lng", longitude)
            .addValue("lat", latitude)
            .addValue("radius", radiusMeters)
            .addValue("limit", limit);

        return jdbc.query(
            """
            SELECT id,
                   name,
                   ST_Y(point_geog::geometry) AS lat,
                   ST_X(point_geog::geometry) AS lng,
                   verification_state,
                   source,
                   access_notes,
                   active_hours,
                   ST_Distance(point_geog, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography) AS distance_m
            FROM pickup_points
            WHERE enabled = TRUE
              AND ST_DWithin(point_geog, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radius)
            ORDER BY distance_m ASC
            LIMIT :limit
            """,
            params,
            (rs, rowNum) -> new PickupPointRecord(
                UUID.fromString(rs.getString("id")),
                rs.getString("name"),
                rs.getDouble("lat"),
                rs.getDouble("lng"),
                rs.getString("verification_state"),
                rs.getString("source"),
                rs.getString("access_notes"),
                rs.getString("active_hours"),
                rs.getDouble("distance_m")
            )
        );
    }
}
