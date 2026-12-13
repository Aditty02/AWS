package in.routiq.modules.geofencing.domain;

import java.util.UUID;

/**
 * Curated or synthetic pickup point returned from PostGIS proximity queries.
 */
public record PickupPointRecord(
    UUID id,
    String name,
    double latitude,
    double longitude,
    String verificationState,
    String source,
    String accessNotes,
    String activeHours,
    double distanceMeters
) {
}
