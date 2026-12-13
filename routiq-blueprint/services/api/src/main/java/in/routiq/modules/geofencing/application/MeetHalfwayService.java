package in.routiq.modules.geofencing.application;

import in.routiq.common.DomainException;
import in.routiq.modules.geofencing.domain.PickupPointRecord;
import in.routiq.modules.geofencing.infrastructure.PickupPointRepository;
import in.routiq.modules.navigation.domain.RoutingProvider;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Meet-halfway pickup suggestion engine using approved/public pickup points
 * scored by actual pedestrian walking route + driver road detour (never geometric midpoint alone).
 */
@Service
public class MeetHalfwayService {

    private static final int MAX_MATRIX_DESTINATIONS = 10;

    private final PickupPointRepository pickupPointRepository;
    private final RoutingProvider routingProvider;

    public MeetHalfwayService(PickupPointRepository pickupPointRepository, RoutingProvider routingProvider) {
        this.pickupPointRepository = pickupPointRepository;
        this.routingProvider = routingProvider;
    }

    @Transactional(readOnly = true)
    public List<MeetHalfwayCandidate> suggestMeetHalfway(
        double driverOriginLat,
        double driverOriginLng,
        double driverDestLat,
        double driverDestLng,
        double riderLat,
        double riderLng,
        double radiusMeters
    ) {
        RoutingProvider.GeoPoint driverOrigin = validatePoint(driverOriginLat, driverOriginLng);
        RoutingProvider.GeoPoint driverDest = validatePoint(driverDestLat, driverDestLng);
        RoutingProvider.GeoPoint riderOrigin = validatePoint(riderLat, riderLng);

        double clampedRadius = Math.min(Math.max(radiusMeters, 100.0), 10000.0);
        List<PickupPointRecord> nearbyPoints = pickupPointRepository.findNear(
            riderLat,
            riderLng,
            clampedRadius,
            MAX_MATRIX_DESTINATIONS
        );
        if (nearbyPoints.isEmpty()) {
            return List.of();
        }

        List<RoutingProvider.GeoPoint> pointCoords = nearbyPoints.stream()
            .map(p -> new RoutingProvider.GeoPoint(p.latitude(), p.longitude()))
            .toList();

        // 1. Pedestrian walking times/distances from rider to approved pickup points.
        RoutingProvider.TravelMatrix walkMatrix = routingProvider.getMatrix(
            new RoutingProvider.MatrixRequest("walking", List.of(riderOrigin), pointCoords)
        );
        // 2. Driver baseline road route + candidate pickup leg costs.
        RoutingProvider.RouteResult directDriverRoute = routingProvider.getRoute(
            new RoutingProvider.RouteRequest("driving", List.of(driverOrigin, driverDest))
        );
        RoutingProvider.TravelMatrix driverToPoint = routingProvider.getMatrix(
            new RoutingProvider.MatrixRequest("driving", List.of(driverOrigin), pointCoords)
        );
        RoutingProvider.TravelMatrix pointToDest = routingProvider.getMatrix(
            new RoutingProvider.MatrixRequest("driving", pointCoords, List.of(driverDest))
        );

        List<MeetHalfwayCandidate> ranked = new ArrayList<>();
        for (int i = 0; i < nearbyPoints.size(); i++) {
            PickupPointRecord pt = nearbyPoints.get(i);
            long walkDurationSec = walkMatrix.durationsSeconds()[0][i];
            long walkDistanceM = walkMatrix.distancesMeters().length > 0 ? walkMatrix.distancesMeters()[0][i] : Math.round(pt.distanceMeters());
            long leg1Sec = driverToPoint.durationsSeconds()[0][i];
            long leg2Sec = pointToDest.durationsSeconds()[i][0];

            if (walkDurationSec < 0 || leg1Sec < 0 || leg2Sec < 0) {
                continue;
            }

            long driverDetourSec = Math.max(0L, (leg1Sec + leg2Sec) - directDriverRoute.durationSeconds());
            long combinedCostSec = walkDurationSec + driverDetourSec;

            ranked.add(new MeetHalfwayCandidate(
                pt,
                walkDistanceM,
                walkDurationSec,
                driverDetourSec,
                combinedCostSec
            ));
        }

        ranked.sort(Comparator.comparingLong(MeetHalfwayCandidate::combinedCostSeconds));
        return ranked;
    }

    private RoutingProvider.GeoPoint validatePoint(double lat, double lng) {
        try {
            return new RoutingProvider.GeoPoint(lat, lng);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("VALIDATION_FAILED", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Approved pickup point ranked by actual walking + driving road costs.
     */
    public record MeetHalfwayCandidate(
        PickupPointRecord pickupPoint,
        long walkingDistanceMeters,
        long walkingDurationSeconds,
        long driverDetourSeconds,
        long combinedCostSeconds
    ) {
    }
}
