package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Verifies Flyway migrations, PostGIS extension, and spatial indexes against PostgreSQL + PostGIS.
 * Run with: {@code ./gradlew integrationTest} when PostgreSQL + PostGIS is configured.
 */
@Tag("integration")
@SpringBootTest
class PostgisMigrationIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void postgisExtensionAndSpatialIndexesArePresent() {
        String postgisVersion = jdbcTemplate.queryForObject("SELECT PostGIS_Version()", String.class);
        assertThat(postgisVersion).isNotBlank();

        List<String> gistIndexes = jdbcTemplate.queryForList(
            """
            SELECT indexname
            FROM pg_indexes
            WHERE schemaname = 'public'
              AND indexdef ILIKE '%USING gist%'
            """,
            String.class
        );

        assertThat(gistIndexes).contains(
            "idx_pickup_points_geog",
            "idx_ride_offers_origin_geog",
            "idx_ride_requests_origin_geog",
            "idx_location_pings_point_geog"
        );
    }

    @Test
    void stDWithinGeographyRadiusWorksInMeters() {
        Boolean inside500m = jdbcTemplate.queryForObject(
            """
            SELECT ST_DWithin(
                ST_SetSRID(ST_MakePoint(85.820000, 20.350000), 4326)::geography,
                ST_SetSRID(ST_MakePoint(85.824300, 20.350000), 4326)::geography,
                500.0
            )
            """,
            Boolean.class
        );
        Boolean outside500m = jdbcTemplate.queryForObject(
            """
            SELECT ST_DWithin(
                ST_SetSRID(ST_MakePoint(85.820000, 20.350000), 4326)::geography,
                ST_SetSRID(ST_MakePoint(85.828600, 20.350000), 4326)::geography,
                500.0
            )
            """,
            Boolean.class
        );

        assertThat(inside500m).isTrue();
        assertThat(outside500m).isFalse();
    }
}
