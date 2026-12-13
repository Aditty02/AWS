package in.routiq.modules.rides.domain;

/**
 * PostGIS coarse-filtered ride offer candidate. Proximity meters are a spatial filter only,
 * not a substitute for road-network ETA or detour.
 */
public record NearbyOfferCandidate(
    RideOfferRecord offer,
    double originProximityMeters,
    double destinationProximityMeters
) {
}
