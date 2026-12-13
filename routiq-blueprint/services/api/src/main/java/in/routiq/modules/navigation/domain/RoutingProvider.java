package in.routiq.modules.navigation.domain;

import java.util.List;

/**
 * Backend boundary for road-network routing, travel matrices, and GPS trace snapping.
 * Implementations live under {@code modules.navigation.infrastructure}.
 */
public interface RoutingProvider {

    RouteResult getRoute(RouteRequest request);

    TravelMatrix getMatrix(MatrixRequest request);

    MatchedTrace matchTrace(TraceRequest request);

    /**
     * Geographic coordinate in WGS84. Validation enforces latitude/longitude bounds.
     */
    record GeoPoint(double latitude, double longitude) {
        public GeoPoint {
            if (latitude < -90.0 || latitude > 90.0) {
                throw new IllegalArgumentException("latitude must be between -90 and 90");
            }
            if (longitude < -180.0 || longitude > 180.0) {
                throw new IllegalArgumentException("longitude must be between -180 and 180");
            }
        }
    }

    /**
     * Ordered road route request between two or more waypoints.
     */
    record RouteRequest(String profile, List<GeoPoint> waypoints) {
    }

    /**
     * Road-network route summary and GeoJSON-ordered LineString coordinates.
     */
    record RouteResult(
        String provider,
        String profile,
        long distanceMeters,
        long durationSeconds,
        List<GeoPoint> geometry,
        String payloadHash
    ) {
    }

    /**
     * Travel-time/distance matrix request for candidate origins and destinations.
     */
    record MatrixRequest(String profile, List<GeoPoint> origins, List<GeoPoint> destinations) {
    }

    /**
     * Matrix of road durations and distances indexed by [origin][destination].
     */
    record TravelMatrix(
        String provider,
        long[][] durationsSeconds,
        long[][] distancesMeters
    ) {
    }

    /**
     * GPS trace snapping request.
     */
    record TraceRequest(String profile, List<GeoPoint> samples) {
    }

    /**
     * Snapped road trace result.
     */
    record MatchedTrace(
        String provider,
        double confidence,
        List<GeoPoint> snappedGeometry
    ) {
    }
}
