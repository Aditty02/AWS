package in.routiq.modules.rides.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted ride request created by a student acting as trip rider.
 */
public record RideRequestRecord(
    UUID id,
    UUID riderStudentId,
    double originLat,
    double originLng,
    double destLat,
    double destLng,
    String originLabel,
    String destinationLabel,
    Instant windowStart,
    Instant windowEnd,
    int seatsNeeded,
    int maxWalkMeters,
    Integer preferredWheelerCount,
    String status,
    Instant createdAt
) {
}
