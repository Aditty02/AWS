package in.routiq.modules.vehicles.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.vehicles.application.VehicleService;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated endpoints for student vehicle management.
 */
@RestController
@RequestMapping("/api/v1/me/vehicles")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public List<VehicleResponse> listMyVehicles(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return vehicleService.listMine(principal).stream()
            .map(VehicleResponse::from)
            .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleResponse registerVehicle(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody RegisterVehicleRequest request
    ) {
        return VehicleResponse.from(
            vehicleService.register(
                principal,
                request.vehicleType(),
                request.wheelerCount(),
                request.makeModel(),
                request.color(),
                request.registrationLast4(),
                request.seatCapacity()
            )
        );
    }

    /**
     * Request payload to register a student-owned vehicle.
     */
    public record RegisterVehicleRequest(
        @NotBlank String vehicleType,
        @Min(2) @Max(8) Integer wheelerCount,
        @Size(max = 120) String makeModel,
        @NotBlank @Size(max = 40) String color,
        @Size(max = 16) String registrationLast4,
        @Min(1) @Max(8) int seatCapacity
    ) {
    }

    /**
     * Publicly safe vehicle view (verification status defaults to UNVERIFIED).
     */
    public record VehicleResponse(
        UUID id,
        String vehicleType,
        int wheelerCount,
        String makeModel,
        String color,
        String registrationLast4,
        String verificationStatus,
        int seatCapacity,
        Instant createdAt
    ) {
        static VehicleResponse from(VehicleRecord record) {
            return new VehicleResponse(
                record.id(),
                record.vehicleType(),
                record.wheelerCount(),
                record.makeModel(),
                record.color(),
                record.registrationLast4(),
                record.verificationStatus(),
                record.seatCapacity(),
                record.createdAt()
            );
        }
    }
}
