package in.routiq.modules.navigation.api;

import in.routiq.common.DomainException;
import in.routiq.modules.navigation.domain.RoutingProvider;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Server-side road route estimate endpoint backed by {@link RoutingProvider}.
 */
@RestController
@RequestMapping("/api/v1/routes")
public class RouteEstimateController {

    private final RoutingProvider routingProvider;

    public RouteEstimateController(RoutingProvider routingProvider) {
        this.routingProvider = routingProvider;
    }

    @GetMapping("/estimate")
    public RouteEstimateResponse estimateRoute(
        @RequestParam double originLat,
        @RequestParam double originLng,
        @RequestParam double destLat,
        @RequestParam double destLng,
        @RequestParam(defaultValue = "driving") String profile
    ) {
        RoutingProvider.GeoPoint origin;
        RoutingProvider.GeoPoint dest;
        try {
            origin = new RoutingProvider.GeoPoint(originLat, originLng);
            dest = new RoutingProvider.GeoPoint(destLat, destLng);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("VALIDATION_FAILED", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }

        RoutingProvider.RouteResult result = routingProvider.getRoute(
            new RoutingProvider.RouteRequest(profile, List.of(origin, dest))
        );
        return RouteEstimateResponse.from(result);
    }

    /**
     * Road-network route estimate response (GeoJSON-ordered coordinates for Mapbox GL JS).
     */
    public record RouteEstimateResponse(
        String provider,
        String profile,
        long distanceMeters,
        long durationSeconds,
        List<List<Double>> coordinatesLngLat,
        String payloadHash
    ) {
        static RouteEstimateResponse from(RoutingProvider.RouteResult result) {
            List<List<Double>> coords = result.geometry().stream()
                .map(p -> List.of(p.longitude(), p.latitude()))
                .toList();
            return new RouteEstimateResponse(
                result.provider(),
                result.profile(),
                result.distanceMeters(),
                result.durationSeconds(),
                coords,
                result.payloadHash()
            );
        }
    }
}
