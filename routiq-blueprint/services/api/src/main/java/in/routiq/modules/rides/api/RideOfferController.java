package in.routiq.modules.rides.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.NearbyOfferCandidate;
import in.routiq.modules.rides.domain.RideOfferRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ride offer publishing and PostGIS nearby candidate search endpoints.
 */
@RestController
@RequestMapping("/api/v1/ride-offers")
public class RideOfferController {

    private final RideService rideService;

    public RideOfferController(RideService rideService) {
        this.rideService = rideService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RideOfferRecord createOffer(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateOfferRequest request
    ) {
        return rideService.createOffer(
            principal,
            idempotencyKey,
            new RideService.CreateOfferCommand(
                request.vehicleId(),
                request.originLat(),
                request.originLng(),
                request.destLat(),
                request.destLng(),
                request.originLabel(),
                request.destinationLabel(),
                request.departureStart(),
                request.departureEnd(),
                request.seatsTotal(),
                request.maxDetourSeconds(),
                request.groupPreference()
            )
        );
    }

    @GetMapping("/mine")
    public List<RideOfferRecord> listMyOffers(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return rideService.listMyOffers(principal);
    }

    @GetMapping("/{offerId}")
    public RideOfferRecord getOffer(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID offerId
    ) {
        return rideService.getOffer(principal, offerId);
    }

    @GetMapping("/nearby")
    public List<NearbyOfferCandidate> findNearby(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @RequestParam double originLat,
        @RequestParam double originLng,
        @RequestParam double destLat,
        @RequestParam double destLng,
        @RequestParam Instant windowStart,
        @RequestParam Instant windowEnd,
        @RequestParam(defaultValue = "3000") double radiusMeters,
        @RequestParam(defaultValue = "1") int seatsNeeded,
        @RequestParam(required = false) Integer preferredWheelerCount
    ) {
        return rideService.findNearbyOffers(
            principal,
            originLat,
            originLng,
            destLat,
            destLng,
            windowStart,
            windowEnd,
            radiusMeters,
            seatsNeeded,
            preferredWheelerCount
        );
    }

    /**
     * Request payload to publish a ride offer.
     */
    public record CreateOfferRequest(
        @NotNull UUID vehicleId,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        @NotBlank @Size(max = 200) String originLabel,
        @NotBlank @Size(max = 200) String destinationLabel,
        @NotNull Instant departureStart,
        @NotNull Instant departureEnd,
        @Min(1) @Max(8) int seatsTotal,
        @Min(0) @Max(3600) int maxDetourSeconds,
        @Size(max = 32) String groupPreference
    ) {
    }
}
