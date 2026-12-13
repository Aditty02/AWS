package in.routiq.modules.matching.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Persisted match proposal linking one ride offer and one passenger request.
 */
public record MatchProposalRecord(
    UUID id,
    UUID offerId,
    UUID requestId,
    UUID driverStudentId,
    UUID riderStudentId,
    String driverDisplayName,
    String riderDisplayName,
    String originLabel,
    String destinationLabel,
    UUID pickupPointId,
    UUID routeSnapshotId,
    UUID confirmedGroupId,
    double score,
    String explanationJson,
    int detourSeconds,
    int walkMeters,
    Integer estimatedCostCapInr,
    Instant driverAcceptedAt,
    Instant riderAcceptedAt,
    Instant expiresAt,
    String status,
    Instant createdAt
) {
}
