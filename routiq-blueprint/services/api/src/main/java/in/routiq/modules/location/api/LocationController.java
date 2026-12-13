package in.routiq.modules.location.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.location.application.LocationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Active-trip foreground location ping, route-deviation dismiss, and member status endpoints.
 */
@RestController
@RequestMapping("/api/v1/groups/{groupId}")
public class LocationController {

    private final LocationService locationService;

    public LocationController(LocationService locationService) {
        this.locationService = locationService;
    }

    @PostMapping("/location-pings")
    public LocationService.PingReceipt submitPing(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @Valid @RequestBody SubmitPingRequest request
    ) {
        return locationService.submitPing(
            principal,
            groupId,
            request.latitude(),
            request.longitude(),
            request.accuracyMeters(),
            request.sequenceNumber(),
            request.recordedAt()
        );
    }

    @PostMapping("/location-sharing/stop")
    public void stopSharing(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        locationService.stopSharing(principal, groupId);
    }

    @PostMapping("/route-deviation/dismiss")
    public void dismissRouteDeviation(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        locationService.dismissDeviationAlert(principal, groupId);
    }

    @GetMapping("/location-latest")
    public List<LocationService.MemberLocationView> getLatestLocations(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        return locationService.getLatestLocations(principal, groupId);
    }

    /**
     * Foreground location ping payload.
     */
    public record SubmitPingRequest(
        double latitude,
        double longitude,
        @Min(0) float accuracyMeters,
        @Min(1) long sequenceNumber,
        @NotNull Instant recordedAt
    ) {
    }
}
