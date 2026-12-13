package in.routiq.modules.rides.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted ride offer offered by a student acting as trip driver.
 */
public record RideOfferRecord(
    UUID id,
    UUID driverStudentId,
    String driverDisplayName,
    UUID vehicleId,
    String vehicleType,
    int wheelerCount,
    double originLat,
    double originLng,
    double destLat,
    double destLng,
    String originLabel,
    String destinationLabel,
    Instant departureStart,
    Instant departureEnd,
    int seatsTotal,
    int seatsAvailable,
    int maxDetourSeconds,
    String groupPreference,
    String status,
    Instant createdAt
) {
}
