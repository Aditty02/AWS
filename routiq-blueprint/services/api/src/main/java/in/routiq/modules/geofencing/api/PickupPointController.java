package in.routiq.modules.geofencing.api;

import in.routiq.common.DomainException;
import in.routiq.modules.geofencing.application.MeetHalfwayService;
import in.routiq.modules.geofencing.domain.PickupPointRecord;
import in.routiq.modules.geofencing.infrastructure.PickupPointRepository;
import in.routiq.modules.navigation.domain.RoutingProvider;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Spatial lookup and meet-halfway pickup suggestion endpoints.
 */
@RestController
@RequestMapping("/api/v1/pickup-points")
public class PickupPointController {

    private final PickupPointRepository pickupPointRepository;
    private final MeetHalfwayService meetHalfwayService;

    public PickupPointController(
        PickupPointRepository pickupPointRepository,
        MeetHalfwayService meetHalfwayService
    ) {
        this.pickupPointRepository = pickupPointRepository;
        this.meetHalfwayService = meetHalfwayService;
    }

    @GetMapping
    public List<PickupPointRecord> findNear(
        @RequestParam double nearLat,
        @RequestParam double nearLng,
        @RequestParam(defaultValue = "2000") double radiusMeters,
        @RequestParam(defaultValue = "20") int limit
    ) {
        try {
            new RoutingProvider.GeoPoint(nearLat, nearLng);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("VALIDATION_FAILED", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
        double clampedRadius = Math.min(Math.max(radiusMeters, 50.0), 20000.0);
        int clampedLimit = Math.min(Math.max(limit, 1), 50);
        return pickupPointRepository.findNear(nearLat, nearLng, clampedRadius, clampedLimit);
    }

    @GetMapping("/meet-halfway")
    public List<MeetHalfwayService.MeetHalfwayCandidate> meetHalfway(
        @RequestParam double driverOriginLat,
        @RequestParam double driverOriginLng,
        @RequestParam double driverDestLat,
        @RequestParam double driverDestLng,
        @RequestParam double riderLat,
        @RequestParam double riderLng,
        @RequestParam(defaultValue = "2500") double radiusMeters
    ) {
        return meetHalfwayService.suggestMeetHalfway(
            driverOriginLat,
            driverOriginLng,
            driverDestLat,
            driverDestLng,
            riderLat,
            riderLng,
            radiusMeters
        );
    }
}
