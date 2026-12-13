package in.routiq.modules.rides.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Confirmed ride group aggregate and authorized participant view.
 */
public record RideGroupDetail(
    UUID id,
    UUID offerId,
    UUID routeSnapshotId,
    String status,
    String originLabel,
    String destinationLabel,
    double originLat,
    double originLng,
    double destLat,
    double destLng,
    Instant departureStart,
    Instant departureEnd,
    String lockedFarePolicyJson,
    boolean deviationAlertActive,
    Instant startedAt,
    Instant completedAt,
    Instant createdAt,
    List<RideGroupMemberView> members
) {

    /**
     * Publicly safe per-trip member summary visible only to confirmed group members.
     * Never exposes university email, phone number, gender, or emergency contacts.
     */
    public record RideGroupMemberView(
        UUID id,
        UUID studentId,
        String displayName,
        String tripRole,
        int seatsReserved,
        UUID pickupPointId,
        String memberStatus,
        boolean sharingEnabled,
        Instant pickedUpAt,
        Instant droppedOffAt
    ) {
    }
}
