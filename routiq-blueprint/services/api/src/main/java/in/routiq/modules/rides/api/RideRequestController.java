package in.routiq.modules.rides.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.RideRequestRecord;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Passenger ride request endpoints.
 */
@RestController
@RequestMapping("/api/v1/ride-requests")
public class RideRequestController {

    private final RideService rideService;

    public RideRequestController(RideService rideService) {
        this.rideService = rideService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RideRequestRecord createRequest(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody CreateRideRequestRequest request
    ) {
        return rideService.createRequest(
            principal,
            idempotencyKey,
            new RideService.CreateRequestCommand(
                request.originLat(),
                request.originLng(),
                request.destLat(),
                request.destLng(),
                request.originLabel(),
                request.destinationLabel(),
                request.windowStart(),
                request.windowEnd(),
                request.seatsNeeded(),
                request.maxWalkMeters(),
                request.preferredWheelerCount()
            )
        );
    }

    @GetMapping("/mine")
    public List<RideRequestRecord> listMyRequests(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return rideService.listMyRequests(principal);
    }

    @GetMapping("/{requestId}")
    public RideRequestRecord getRequest(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID requestId
    ) {
        return rideService.getRequest(principal, requestId);
    }

    /**
     * Request payload to submit a passenger seat request.
     */
    public record CreateRideRequestRequest(
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        @NotBlank @Size(max = 200) String originLabel,
        @NotBlank @Size(max = 200) String destinationLabel,
        @NotNull Instant windowStart,
        @NotNull Instant windowEnd,
        @Min(1) @Max(4) int seatsNeeded,
        @Min(0) @Max(5000) int maxWalkMeters,
        @Min(2) @Max(8) Integer preferredWheelerCount
    ) {
    }
}
