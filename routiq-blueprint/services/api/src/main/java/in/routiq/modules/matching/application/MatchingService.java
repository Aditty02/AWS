package in.routiq.modules.matching.application;

import in.routiq.common.DomainException;
import in.routiq.common.IdempotencyService;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.geofencing.infrastructure.PickupPointRepository;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.matching.domain.MatchingConstraintEvaluator;
import in.routiq.modules.matching.infrastructure.MatchProposalRepository;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.notifications.application.GroupEventBroadcaster;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.domain.FareLockPolicy;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.rides.infrastructure.RideRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Deterministic ride matching, proposal persistence, and row-locked multi-party confirmation.
 */
@Service
public class MatchingService {

    private static final Set<String> ACCEPTABLE_STATUSES = Set.of("PROPOSED", "ACCEPTED_BY_DRIVER", "ACCEPTED_BY_RIDERS");
    private static final int PROPOSAL_EXPIRY_MINUTES = 15;

    private final StudentAccountService studentAccountService;
    private final RideRepository rideRepository;
    private final MatchProposalRepository proposalRepository;
    private final PickupPointRepository pickupPointRepository;
    private final RoutingProvider routingProvider;
    private final NotificationRepository notificationRepository;
    private final GroupEventBroadcaster groupEventBroadcaster;
    private final IdempotencyService idempotencyService;
    private final RoutiqProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public MatchingService(
        StudentAccountService studentAccountService,
        RideRepository rideRepository,
        MatchProposalRepository proposalRepository,
        PickupPointRepository pickupPointRepository,
        RoutingProvider routingProvider,
        NotificationRepository notificationRepository,
        GroupEventBroadcaster groupEventBroadcaster,
        IdempotencyService idempotencyService,
        RoutiqProperties properties,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.rideRepository = rideRepository;
        this.proposalRepository = proposalRepository;
        this.pickupPointRepository = pickupPointRepository;
        this.routingProvider = routingProvider;
        this.notificationRepository = notificationRepository;
        this.groupEventBroadcaster = groupEventBroadcaster;
        this.idempotencyService = idempotencyService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public List<MatchProposalRecord> searchAndPropose(
        AuthenticatedStudent principal,
        UUID offerId,
        double searchRadiusMeters
    ) {
        StudentRecord driver = studentAccountService.requireActiveStudent(principal);
        RideOfferRecord offer = rideRepository.findOfferById(offerId)
            .orElseThrow(() -> new DomainException("OFFER_NOT_FOUND", "Ride offer not found", HttpStatus.NOT_FOUND));

        if (!offer.driverStudentId().equals(driver.id())) {
            throw new DomainException("FORBIDDEN", "Only the ride host can run match search for this offer", HttpStatus.FORBIDDEN);
        }
        if (offer.seatsAvailable() <= 0) {
            throw new DomainException("SEAT_CAPACITY_REACHED", "No remaining seats on this offer", HttpStatus.CONFLICT);
        }

        double clampedRadius = Math.min(Math.max(searchRadiusMeters, 200.0), 15000.0);
        var candidates = proposalRepository.findCandidateRequestsForOffer(
            offer.id(),
            offer.originLat(),
            offer.originLng(),
            offer.destLat(),
            offer.destLng(),
            offer.departureStart().minus(30, ChronoUnit.MINUTES),
            offer.departureEnd().plus(30, ChronoUnit.MINUTES),
            clampedRadius,
            offer.seatsAvailable(),
            driver.id()
        );

        if (candidates.isEmpty()) {
            return List.of();
        }

        UUID baseRouteSnapshotId = null;
        long baseDurationSec = 0L;
        long baseDistanceMeters = 5000L;
        try {
            RoutingProvider.RouteResult baseRoute = routingProvider.getRoute(
                new RoutingProvider.RouteRequest(
                    "driving",
                    List.of(
                        new RoutingProvider.GeoPoint(offer.originLat(), offer.originLng()),
                        new RoutingProvider.GeoPoint(offer.destLat(), offer.destLng())
                    )
                )
            );
            baseDurationSec = baseRoute.durationSeconds();
            baseDistanceMeters = baseRoute.distanceMeters();
            baseRouteSnapshotId = proposalRepository.insertRouteSnapshot(baseRoute, Instant.now(clock));
        } catch (DomainException ignored) {
            // When routing provider token is unconfigured in local dev, fall back without inventing fake road ETAs.
        }

        List<MatchProposalRecord> created = new ArrayList<>();
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(PROPOSAL_EXPIRY_MINUTES, ChronoUnit.MINUTES);

        for (var cand : candidates) {
            int detourSec = 0;
            long candidateDistanceM = baseDistanceMeters;
            UUID candidateSnapshotId = baseRouteSnapshotId;

            if (baseRouteSnapshotId != null) {
                try {
                    RoutingProvider.RouteResult detourRoute = routingProvider.getRoute(
                        new RoutingProvider.RouteRequest(
                            "driving",
                            List.of(
                                new RoutingProvider.GeoPoint(offer.originLat(), offer.originLng()),
                                new RoutingProvider.GeoPoint(cand.originLat(), cand.originLng()),
                                new RoutingProvider.GeoPoint(cand.destLat(), cand.destLng()),
                                new RoutingProvider.GeoPoint(offer.destLat(), offer.destLng())
                            )
                        )
                    );
                    detourSec = (int) Math.max(0L, detourRoute.durationSeconds() - baseDurationSec);
                    candidateDistanceM = detourRoute.distanceMeters();
                    candidateSnapshotId = proposalRepository.insertRouteSnapshot(detourRoute, now);
                } catch (DomainException ignored) {
                    continue;
                }
            }

            var eval = MatchingConstraintEvaluator.evaluate(
                new MatchingConstraintEvaluator.CandidateInput(
                    driver.id().toString(),
                    cand.riderStudentId().toString(),
                    false,
                    offer.status(),
                    cand.status(),
                    offer.seatsAvailable(),
                    cand.seatsNeeded(),
                    offer.departureStart(),
                    offer.departureEnd(),
                    cand.windowStart(),
                    cand.windowEnd(),
                    offer.groupPreference(),
                    cand.riderGroupPreference(),
                    cand.coarseOriginDistanceMeters(),
                    cand.maxWalkMeters(),
                    detourSec,
                    offer.maxDetourSeconds(),
                    offer.wheelerCount(),
                    cand.preferredWheelerCount()
                )
            );

            if (!eval.compatible()) {
                continue;
            }

            var nearbyPickup = pickupPointRepository.findNear(cand.originLat(), cand.originLng(), 800.0, 1);
            UUID pickupPointId = nearbyPickup.isEmpty() ? null : nearbyPickup.getFirst().id();

            var fareCap = FareLockPolicy.calculate(
                candidateDistanceM,
                Math.max(1, cand.seatsNeeded()),
                properties.analytics().costSharePerKmInr()
            );

            String explanationJson = serializeExplanation(eval);
            MatchProposalRecord proposal = proposalRepository.upsertProposal(
                offer.id(),
                cand.id(),
                pickupPointId,
                candidateSnapshotId,
                eval.score(),
                explanationJson,
                detourSec,
                cand.coarseOriginDistanceMeters(),
                fareCap.maxStudentContributionInr(),
                expiresAt
            );
            created.add(proposal);

            notificationRepository.create(
                cand.riderStudentId(),
                "MATCH_PROPOSED",
                serializeMap(Map.of("proposalId", proposal.id().toString(), "reason", eval.reason()))
            );
        }

        return created;
    }

    @Transactional(readOnly = true)
    public List<MatchProposalRecord> listMyProposals(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return proposalRepository.findByParticipant(student.id());
    }

    @Transactional(readOnly = true)
    public MatchProposalRecord getProposal(AuthenticatedStudent principal, UUID proposalId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        MatchProposalRecord proposal = proposalRepository.findById(proposalId)
            .orElseThrow(() -> new DomainException("PROPOSAL_NOT_FOUND", "Match proposal not found", HttpStatus.NOT_FOUND));
        assertParticipant(student.id(), proposal);
        return proposal;
    }

    @Transactional
    public MatchProposalRecord acceptProposal(
        AuthenticatedStudent principal,
        UUID proposalId,
        String idempotencyKey
    ) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        var cached = idempotencyService.findExisting(actor.id(), "ACCEPT_PROPOSAL", idempotencyKey, MatchProposalRecord.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        MatchProposalRecord proposal = proposalRepository.findByIdForUpdate(proposalId)
            .orElseThrow(() -> new DomainException("PROPOSAL_NOT_FOUND", "Match proposal not found", HttpStatus.NOT_FOUND));
        assertParticipant(actor.id(), proposal);

        if (!ACCEPTABLE_STATUSES.contains(proposal.status())) {
            throw new DomainException("PROPOSAL_NOT_ACCEPTABLE", "Proposal status is " + proposal.status(), HttpStatus.CONFLICT);
        }
        Instant now = Instant.now(clock);
        if (proposal.expiresAt().isBefore(now)) {
            proposalRepository.updateProposalStatus(proposal.id(), "EXPIRED");
            throw new DomainException("PROPOSAL_EXPIRED", "Match proposal has expired", HttpStatus.CONFLICT);
        }

        // Lock offer and request rows in deterministic order to prevent concurrent overbooking.
        var lockedOffer = proposalRepository.lockOfferForUpdate(proposal.offerId());
        var lockedRequest = proposalRepository.lockRequestForUpdate(proposal.requestId());

        if (lockedOffer.seatsAvailable() < lockedRequest.seatsNeeded()) {
            throw new DomainException("SEAT_CAPACITY_REACHED", "Not enough remaining seats on this ride offer", HttpStatus.CONFLICT);
        }
        if (!"ACTIVE".equals(lockedRequest.status()) && !"CONFIRMED".equals(lockedRequest.status())) {
            throw new DomainException("REQUEST_NOT_ACTIVE", "Ride request is no longer active", HttpStatus.CONFLICT);
        }

        Instant driverAcc = proposal.driverAcceptedAt();
        Instant riderAcc = proposal.riderAcceptedAt();
        if (actor.id().equals(proposal.driverStudentId()) && driverAcc == null) {
            driverAcc = now;
        }
        if (actor.id().equals(proposal.riderStudentId()) && riderAcc == null) {
            riderAcc = now;
        }

        String nextStatus;
        if (driverAcc != null && riderAcc != null) {
            nextStatus = "CONFIRMED";
            proposalRepository.updateProposalAcceptance(proposal.id(), driverAcc, riderAcc, nextStatus);
            UUID groupId;
            String lockedPolicyJson = serializeMap(Map.of(
                "lockedMaxContributionInr", proposal.estimatedCostCapInr() != null ? proposal.estimatedCostCapInr() : 0,
                "shortfallPolicy", "LOCKED_CAP_HOST_ABSORBS_OR_RECONFIRM",
                "reacceptanceRequiredIfCapIncreases", true,
                "disclaimer", FareLockPolicy.DISCLAIMER
            ));
            try {
                groupId = proposalRepository.confirmOfferAndCreateOrJoinGroup(
                    lockedOffer,
                    lockedRequest,
                    proposal.pickupPointId(),
                    proposal.routeSnapshotId(),
                    lockedPolicyJson,
                    now
                );
            } catch (IllegalStateException ex) {
                throw new DomainException("SEAT_CAPACITY_REACHED", "Not enough remaining seats on this ride offer", HttpStatus.CONFLICT);
            }

            rideRepository.appendRideEvent(
                groupId,
                "RIDE_MEMBER_ACCEPTED",
                serializeMap(Map.of("proposalId", proposal.id().toString(), "riderId", lockedRequest.riderStudentId().toString())),
                actor.id()
            );
            notificationRepository.create(
                lockedOffer.driverStudentId(),
                "GROUP_CONFIRMED",
                serializeMap(Map.of("groupId", groupId.toString(), "proposalId", proposal.id().toString()))
            );
            notificationRepository.create(
                lockedRequest.riderStudentId(),
                "GROUP_CONFIRMED",
                serializeMap(Map.of("groupId", groupId.toString(), "proposalId", proposal.id().toString()))
            );
            groupEventBroadcaster.publishAfterCommit(
                groupId,
                "RIDE_MEMBER_ACCEPTED",
                Map.of("proposalId", proposal.id().toString(), "riderId", lockedRequest.riderStudentId().toString())
            );
        } else {
            nextStatus = driverAcc != null ? "ACCEPTED_BY_DRIVER" : "ACCEPTED_BY_RIDERS";
            proposalRepository.updateProposalAcceptance(proposal.id(), driverAcc, riderAcc, nextStatus);
            UUID otherStudent = actor.id().equals(proposal.driverStudentId())
                ? proposal.riderStudentId()
                : proposal.driverStudentId();
            notificationRepository.create(
                otherStudent,
                "PROPOSAL_PARTIALLY_ACCEPTED",
                serializeMap(Map.of("proposalId", proposal.id().toString(), "status", nextStatus))
            );
        }

        MatchProposalRecord updated = proposalRepository.findById(proposal.id()).orElseThrow();
        idempotencyService.save(actor.id(), "ACCEPT_PROPOSAL", idempotencyKey, HttpStatus.OK.value(), updated);
        return updated;
    }

    @Transactional
    public MatchProposalRecord declineProposal(AuthenticatedStudent principal, UUID proposalId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        MatchProposalRecord proposal = proposalRepository.findByIdForUpdate(proposalId)
            .orElseThrow(() -> new DomainException("PROPOSAL_NOT_FOUND", "Match proposal not found", HttpStatus.NOT_FOUND));
        assertParticipant(actor.id(), proposal);

        if (!ACCEPTABLE_STATUSES.contains(proposal.status())) {
            throw new DomainException("PROPOSAL_NOT_DECLINABLE", "Proposal status is " + proposal.status(), HttpStatus.CONFLICT);
        }
        String newStatus = actor.id().equals(proposal.riderStudentId()) && proposal.driverAcceptedAt() == null
            ? "WITHDRAWN"
            : "REJECTED";
        proposalRepository.updateProposalStatus(proposal.id(), newStatus);

        UUID otherStudent = actor.id().equals(proposal.driverStudentId())
            ? proposal.riderStudentId()
            : proposal.driverStudentId();
        notificationRepository.create(
            otherStudent,
            "PROPOSAL_DECLINED",
            serializeMap(Map.of("proposalId", proposal.id().toString(), "status", newStatus))
        );
        return proposalRepository.findById(proposal.id()).orElseThrow();
    }

    private void assertParticipant(UUID studentId, MatchProposalRecord proposal) {
        if (!studentId.equals(proposal.driverStudentId()) && !studentId.equals(proposal.riderStudentId())) {
            throw new DomainException("FORBIDDEN", "Not a participant in this match proposal", HttpStatus.FORBIDDEN);
        }
    }

    private String serializeExplanation(MatchingConstraintEvaluator.EvaluationResult eval) {
        return serializeMap(Map.of(
            "reason", eval.reason(),
            "pickupMinutes", eval.pickupMinutes(),
            "departureDiffMinutes", eval.departureDiffMinutes(),
            "detourMinutes", eval.detourMinutes()
        ));
    }

    private String serializeMap(Map<String, Object> payload) {
        return objectMapper.writeValueAsString(payload);
    }
}
