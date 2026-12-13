package in.routiq.modules.navigation.infrastructure.mapbox;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import in.routiq.common.DomainException;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.navigation.domain.RoutingProvider;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Server-side Mapbox Directions/Matrix/Map Matching adapter.
 * Converts Mapbox GeoJSON [longitude, latitude] arrays into {@link GeoPoint} (latitude, longitude).
 */
@Component
public class MapboxRoutingProvider implements RoutingProvider {

    private static final String PROVIDER_NAME = "mapbox";
    private static final Set<String> ALLOWED_PROFILES = Set.of("driving", "driving-traffic", "walking", "cycling");
    private static final int MAX_MATRIX_COORDINATES = 25;

    private final RoutiqProperties properties;
    private final RestClient restClient;

    @Autowired
    public MapboxRoutingProvider(RoutiqProperties properties) {
        this(properties, defaultBuilder(properties));
    }

    public MapboxRoutingProvider(RoutiqProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.restClient = builder
            .baseUrl(properties.mapbox().baseUrl())
            .build();
    }

    private static RestClient.Builder defaultBuilder(RoutiqProperties properties) {
        Duration timeout = Duration.ofMillis(properties.mapbox().timeoutMs());
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(timeout)
            .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(requestFactory);
    }

    @Override
    public RouteResult getRoute(RouteRequest request) {
        String token = requireConfiguredToken();
        String profile = normalizeProfile(request.profile());
        if (request.waypoints() == null || request.waypoints().size() < 2) {
            throw new DomainException("VALIDATION_FAILED", "At least two waypoints are required", HttpStatus.BAD_REQUEST);
        }

        String coords = formatCoordinates(request.waypoints());
        try {
            DirectionsResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path("/directions/v5/mapbox/{profile}/{coords}")
                    .queryParam("geometries", "geojson")
                    .queryParam("overview", "full")
                    .queryParam("access_token", token)
                    .build(profile, coords))
                .retrieve()
                .body(DirectionsResponse.class);

            if (response == null || !"Ok".equalsIgnoreCase(response.code())
                || response.routes() == null || response.routes().isEmpty()) {
                throw new DomainException("ROUTE_UNAVAILABLE", "No road route found for selected coordinates", HttpStatus.UNPROCESSABLE_ENTITY);
            }

            DirectionsRoute best = response.routes().getFirst();
            List<GeoPoint> points = best.geometry() != null && best.geometry().coordinates() != null
                ? best.geometry().coordinates().stream()
                    .filter(pair -> pair.size() >= 2)
                    .map(pair -> new GeoPoint(pair.get(1), pair.get(0)))
                    .toList()
                : List.of();

            if (points.size() < 2) {
                throw new DomainException("ROUTE_UNAVAILABLE", "Route geometry missing from provider response", HttpStatus.BAD_GATEWAY);
            }

            String hash = sha256Hex(profile + "|" + coords + "|" + best.distance() + "|" + best.duration());
            return new RouteResult(
                PROVIDER_NAME,
                profile,
                Math.round(best.distance()),
                Math.round(best.duration()),
                points,
                hash
            );
        } catch (DomainException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new DomainException("ROUTE_UNAVAILABLE", "Routing provider failed to return directions", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @Override
    public TravelMatrix getMatrix(MatrixRequest request) {
        String token = requireConfiguredToken();
        String profile = normalizeProfile(request.profile());
        if (request.origins() == null || request.origins().isEmpty()
            || request.destinations() == null || request.destinations().isEmpty()) {
            throw new DomainException("VALIDATION_FAILED", "Matrix requires at least one origin and destination", HttpStatus.BAD_REQUEST);
        }
        int totalCoords = request.origins().size() + request.destinations().size();
        if (totalCoords > MAX_MATRIX_COORDINATES) {
            throw new DomainException("VALIDATION_FAILED", "Matrix coordinate count exceeds provider limit (25)", HttpStatus.BAD_REQUEST);
        }

        List<GeoPoint> allPoints = new java.util.ArrayList<>(totalCoords);
        allPoints.addAll(request.origins());
        allPoints.addAll(request.destinations());

        String sourcesIdx = indexRange(0, request.origins().size());
        String destIdx = indexRange(request.origins().size(), totalCoords);
        String coords = formatCoordinates(allPoints);

        try {
            MatrixResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path("/directions-matrix/v1/mapbox/{profile}/{coords}")
                    .queryParam("sources", sourcesIdx)
                    .queryParam("destinations", destIdx)
                    .queryParam("annotations", "duration,distance")
                    .queryParam("access_token", token)
                    .build(profile, coords))
                .retrieve()
                .body(MatrixResponse.class);

            if (response == null || !"Ok".equalsIgnoreCase(response.code()) || response.durations() == null) {
                throw new DomainException("ROUTE_UNAVAILABLE", "Matrix calculation unavailable", HttpStatus.UNPROCESSABLE_ENTITY);
            }

            long[][] durations = toLongGrid(response.durations());
            long[][] distances = response.distances() != null ? toLongGrid(response.distances()) : new long[0][0];
            return new TravelMatrix(PROVIDER_NAME, durations, distances);
        } catch (DomainException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new DomainException("ROUTE_UNAVAILABLE", "Routing provider failed to return matrix", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    @Override
    public MatchedTrace matchTrace(TraceRequest request) {
        requireConfiguredToken();
        throw new DomainException("ROUTE_UNAVAILABLE", "Map Matching is scheduled for Phase 3/4", HttpStatus.SERVICE_UNAVAILABLE);
    }

    private String requireConfiguredToken() {
        String token = properties.mapbox().serverToken();
        if (token == null || token.isBlank()) {
            throw new DomainException("ROUTE_UNAVAILABLE", "Routing provider token is not configured", HttpStatus.SERVICE_UNAVAILABLE);
        }
        return token.trim();
    }

    private String normalizeProfile(String profile) {
        String normalized = (profile == null || profile.isBlank()) ? "driving" : profile.trim().toLowerCase();
        if (!ALLOWED_PROFILES.contains(normalized)) {
            throw new DomainException("VALIDATION_FAILED", "Unsupported routing profile", HttpStatus.BAD_REQUEST);
        }
        return normalized;
    }

    private String formatCoordinates(List<GeoPoint> points) {
        return points.stream()
            .map(p -> p.longitude() + "," + p.latitude())
            .collect(Collectors.joining(";"));
    }

    private String indexRange(int startInclusive, int endExclusive) {
        return java.util.stream.IntStream.range(startInclusive, endExclusive)
            .mapToObj(Integer::toString)
            .collect(Collectors.joining(";"));
    }

    private long[][] toLongGrid(List<List<Double>> grid) {
        long[][] result = new long[grid.size()][];
        for (int i = 0; i < grid.size(); i++) {
            List<Double> row = grid.get(i);
            result[i] = new long[row.size()];
            for (int j = 0; j < row.size(); j++) {
                Double val = row.get(j);
                result[i][j] = val != null ? Math.round(val) : -1L;
            }
        }
        return result;
    }

    private String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            return Integer.toHexString(input.hashCode());
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DirectionsResponse(String code, List<DirectionsRoute> routes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DirectionsRoute(double distance, double duration, GeoJsonLineString geometry) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GeoJsonLineString(String type, List<List<Double>> coordinates) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MatrixResponse(String code, List<List<Double>> durations, List<List<Double>> distances) {
    }
}
