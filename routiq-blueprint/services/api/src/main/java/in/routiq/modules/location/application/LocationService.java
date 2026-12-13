package in.routiq.modules.location.application;

import in.routiq.common.DomainException;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.location.domain.LocationPingValidator;
import in.routiq.modules.location.domain.RouteDeviationEvaluator;
import in.routiq.modules.location.infrastructure.LocationPingRepository;
import in.routiq.modules.notifications.application.GroupEventBroadcaster;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.domain.RideGroupDetail;
import in.routiq.modules.rides.infrastructure.RideGroupRepository;
import in.routiq.modules.rides.infrastructure.RideRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Application service for foreground active-trip location sharing, geofence evaluation,
 * multi-sample route deviation alerts, and ping expiry.
 */
@Service
public class LocationService {

    private static final double DEFAULT_PICKUP_GEOFENCE_METERS = 100.0;

    private final StudentAccountService studentAccountService;
    private final RideGroupRepository groupRepository;
    private final RideRepository rideRepository;
    private final LocationPingRepository pingRepository;
    private final NotificationRepository notificationRepository;
    private final GroupEventBroadcaster broadcaster;
    private final RoutiqProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public LocationService(
        StudentAccountService studentAccountService,
        RideGroupRepository groupRepository,
        RideRepository rideRepository,
        LocationPingRepository pingRepository,
        NotificationRepository notificationRepository,
        GroupEventBroadcaster broadcaster,
        RoutiqProperties properties,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.groupRepository = groupRepository;
        this.rideRepository = rideRepository;
        this.pingRepository = pingRepository;
        this.notificationRepository = notificationRepository;
        this.broadcaster = broadcaster;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public PingReceipt submitPing(
        AuthenticatedStudent principal,
        UUID groupId,
        double latitude,
        double longitude,
        float accuracyMeters,
        long sequenceNumber,
        Instant recordedAt
    ) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        RideGroupDetail detail = groupRepository.findDetailById(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));

        var member = detail.members().stream()
            .filter(m -> m.studentId().equals(actor.id()))
            .findFirst()
            .orElseThrow(() -> new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN));

        if (!"IN_PROGRESS".equals(detail.status())) {
            throw new DomainException("LOCATION_SHARING_NOT_ACTIVE", "Location pings allowed only while trip is IN_PROGRESS", HttpStatus.CONFLICT);
        }
        if ("CANCELLED".equals(member.memberStatus())
            || "REJECTED".equals(member.memberStatus())
            || "NO_SHOW".equals(member.memberStatus())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Inactive group member cannot send location pings", HttpStatus.FORBIDDEN);
        }

        Instant now = Instant.now(clock);
        var previous = pingRepository.findLatestForMember(groupId, actor.id());
        var verdict = LocationPingValidator.validate(
            latitude, longitude, accuracyMeters, sequenceNumber, recordedAt, now, previous
        );
        if (!verdict.accepted()) {
            throw new DomainException(verdict.errorCode(), verdict.reason(), HttpStatus.BAD_REQUEST);
        }

        groupRepository.setMemberSharingEnabled(groupId, actor.id(), true);
        Instant expiresAt = now.plus(properties.location().retentionHours(), ChronoUnit.HOURS);
        pingRepository.insertPing(groupId, actor.id(), latitude, longitude, accuracyMeters, sequenceNumber, recordedAt, expiresAt);

        boolean atPickup = false;
        if (verdict.highQuality() && member.pickupPointId() != null) {
            atPickup = pingRepository.isWithinPickupPointRadius(
                member.pickupPointId(), latitude, longitude, DEFAULT_PICKUP_GEOFENCE_METERS
            );
        }

        boolean deviationAlertActive = false;
        if ("DRIVER".equals(member.tripRole())) {
            var devState = pingRepository.findDeviationState(groupId, latitude, longitude);
            if (devState.isPresent()) {
                var state = devState.get();
                var decision = RouteDeviationEvaluator.evaluate(
                    verdict.highQuality(),
                    state.distanceFromRouteMeters(),
                    properties.analytics().routeDeviationCorridorMeters(),
                    state.consecutiveOffRouteCount(),
                    properties.analytics().routeDeviationConsecutiveSamples(),
                    state.alertActive()
                );
                pingRepository.updateDeviationState(groupId, decision.nextConsecutiveCount(), decision.alertActive());
                deviationAlertActive = decision.alertActive();

                if (decision.shouldEmitReviewAlert()) {
                    String payloadJson = objectMapper.writeValueAsString(Map.of(
                        "groupId", groupId.toString(),
                        "message", RouteDeviationEvaluator.NEUTRAL_ALERT_MESSAGE,
                        "consecutiveSamples", decision.nextConsecutiveCount()
                    ));
                    rideRepository.appendRideEvent(groupId, "ROUTE_DEVIATION_REVIEW", payloadJson, actor.id());
                    for (var m : detail.members()) {
                        if (!"CANCELLED".equals(m.memberStatus()) && !"REJECTED".equals(m.memberStatus())) {
                            notificationRepository.create(m.studentId(), "ROUTE_DEVIATION_REVIEW", payloadJson);
                        }
                    }
                    broadcaster.publishAfterCommit(
                        groupId,
                        "ROUTE_DEVIATION_REVIEW",
                        Map.of("message", RouteDeviationEvaluator.NEUTRAL_ALERT_MESSAGE)
                    );
                }
            }
        }

        broadcaster.publishAfterCommit(
            groupId,
            "LOCATION_UPDATED",
            Map.of(
                "studentId", actor.id().toString(),
                "latitude", latitude,
                "longitude", longitude,
                "accuracyMeters", accuracyMeters,
                "highQuality", verdict.highQuality(),
                "atPickupGeofence", atPickup,
                "deviationAlertActive", deviationAlertActive,
                "recordedAt", recordedAt.toString()
            )
        );

        return new PingReceipt(true, verdict.highQuality(), atPickup, deviationAlertActive, "LIVE", expiresAt);
    }

    @Transactional
    public void dismissDeviationAlert(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        if (!groupRepository.isActiveMember(groupId, actor.id())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN);
        }
        pingRepository.dismissDeviationAlert(groupId);
        rideRepository.appendRideEvent(groupId, "ROUTE_DEVIATION_DISMISSED", "{}", actor.id());
    }

    @Transactional
    public void stopSharing(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        if (!groupRepository.isActiveMember(groupId, actor.id())) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not a member of this ride group", HttpStatus.FORBIDDEN);
        }
        groupRepository.setMemberSharingEnabled(groupId, actor.id(), false);
        broadcaster.publishAfterCommit(groupId, "LOCATION_SHARING_STOPPED", Map.of("studentId", actor.id().toString()));
    }

    @Transactional(readOnly = true)
    public List<MemberLocationView> getLatestLocations(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        RideGroupDetail detail = groupRepository.findDetailById(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));
        boolean isActiveMember = detail.members().stream()
            .anyMatch(m -> m.studentId().equals(actor.id())
                && ("ACCEPTED".equals(m.memberStatus())
                    || "PICKED_UP".equals(m.memberStatus())
                    || "DROPPED_OFF".equals(m.memberStatus())));
        if (!isActiveMember) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not an active member of this ride group", HttpStatus.FORBIDDEN);
        }
        if (!"IN_PROGRESS".equals(detail.status())) {
            throw new DomainException("LOCATION_SHARING_NOT_ACTIVE", "Live locations are available only during active trips", HttpStatus.CONFLICT);
        }

        Instant now = Instant.now(clock);
        return pingRepository.findLatestByGroup(groupId).stream()
            .map(row -> new MemberLocationView(
                row.studentId(),
                row.displayName(),
                row.tripRole(),
                row.sharingEnabled(),
                LocationPingValidator.classifyFreshness(row.sharingEnabled(), row.recordedAt(), now),
                row.sharingEnabled() ? row.latitude() : null,
                row.sharingEnabled() ? row.longitude() : null,
                row.sharingEnabled() ? row.accuracyMeters() : null,
                row.recordedAt()
            ))
            .toList();
    }

    /**
     * Receipt returned to the client after foreground ping ingestion.
     */
    public record PingReceipt(
        boolean accepted,
        boolean highQuality,
        boolean withinPickupGeofence,
        boolean routeDeviationAlertActive,
        String freshness,
        Instant expiresAt
    ) {
    }

    /**
     * Member live/stale location summary visible only to confirmed group members during IN_PROGRESS.
     */
    public record MemberLocationView(
        UUID studentId,
        String displayName,
        String tripRole,
        boolean sharingEnabled,
        String freshness,
        Double latitude,
        Double longitude,
        Float accuracyMeters,
        Instant recordedAt
    ) {
    }
}
