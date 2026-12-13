package in.routiq.modules.vehicles.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Student-owned vehicle persisted for offering rides.
 */
public record VehicleRecord(
    UUID id,
    UUID ownerStudentId,
    String vehicleType,
    int wheelerCount,
    String makeModel,
    String color,
    String registrationLast4,
    String verificationStatus,
    int seatCapacity,
    boolean active,
    Instant createdAt
) {
}
