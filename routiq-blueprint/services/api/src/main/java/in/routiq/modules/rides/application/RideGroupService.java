package in.routiq.modules.rides.application;

import in.routiq.common.DomainException;
import in.routiq.common.IdempotencyService;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.notifications.application.GroupEventBroadcaster;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.domain.RideGroupDetail;
import in.routiq.modules.rides.infrastructure.RideGroupRepository;
import in.routiq.modules.rides.infrastructure.RideRepository;
import in.routiq.modules.safety.infrastructure.SafetyRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Application service managing confirmed ride groups, cancellations, no-shows, and active-trip lifecycle.
 */
@Service
public class RideGroupService {

    private final StudentAccountService studentAccountService;
    private final RideGroupRepository groupRepository;
    private final RideRepository rideRepository;
    private final NotificationRepository notificationRepository;
    private final SafetyRepository safetyRepository;
    private final GroupEventBroadcaster broadcaster;
    private final RoutingProvider routingProvider;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RideGroupService(
        StudentAccountService studentAccountService,
        RideGroupRepository groupRepository,
        RideRepository rideRepository,
        NotificationRepository notificationRepository,
        SafetyRepository safetyRepository,
        GroupEventBroadcaster broadcaster,
        RoutingProvider routingProvider,
        IdempotencyService idempotencyService,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.groupRepository = groupRepository;
        this.rideRepository = rideRepository;
        this.notificationRepository = notificationRepository;
        this.safetyRepository = safetyRepository;
        this.broadcaster = broadcaster;
        this.routingProvider = routingProvider;
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RideGroupDetail> listMyGroups(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return groupRepository.findGroupsForStudent(student.id());
    }

    @Transactional(readOnly = true)
    public RideGroupDetail getGroup(AuthenticatedStudent principal, UUID groupId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        RideGroupDetail detail = groupRepository.findDetailById(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));
        boolean isActiveMember = detail.members().stream()
            .anyMatch(m -> m.studentId().equals(student.id())
                && !"CANCELLED".equals(m.memberStatus())
                && !"REJECTED".equals(m.memberStatus())
                && !"NO_SHOW".equals(m.memberStatus()));
        if (!isActiveMember) {
            throw new DomainException("NOT_GROUP_MEMBER", "Not authorized to access this ride group", HttpStatus.FORBIDDEN);
        }
        return detail;
    }

    @Transactional
    public RideGroupDetail cancelParticipation(
        AuthenticatedStudent principal,
        UUID groupId,
        String idempotencyKey
    ) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        var cached = idempotencyService.findExisting(actor.id(), "CANCEL_GROUP", idempotencyKey, RideGroupDetail.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        var locked = groupRepository.lockGroupForUpdate(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));
        RideGroupDetail detail = getGroup(principal, groupId);

        if ("COMPLETED".equals(locked.status()) || "CANCELLED".equals(locked.status())) {
            throw new DomainException("GROUP_NOT_CANCELLABLE", "Group status is " + locked.status(), HttpStatus.CONFLICT);
        }

        var actorMember = detail.members().stream()
            .filter(m -> m.studentId().equals(actor.id()))
            .findFirst()
            .orElseThrow(() -> new DomainException("NOT_GROUP_MEMBER", "Not a group member", HttpStatus.FORBIDDEN));

        if ("DRIVER".equals(actorMember.tripRole())) {
            groupRepository.updateGroupStatus(groupId, "CANCELLED", null, null);
            groupRepository.cancelAllGroupMembers(groupId);
            groupRepository.updateOfferStatus(locked.offerId(), "CANCELLED", 0);
            rideRepository.appendRideEvent(groupId, "GROUP_CANCELLED_BY_DRIVER", "{}", actor.id());
            notifyOtherMembers(detail, actor.id(), "GROUP_CANCELLED", Map.of("groupId", groupId.toString()));
            broadcaster.publishAfterCommit(groupId, "GROUP_CANCELLED", Map.of("byRole", "DRIVER"));
        } else {
            if ("CANCELLED".equals(actorMember.memberStatus())) {
                return detail;
            }
            groupRepository.updateMemberStatus(groupId, actorMember.id(), "CANCELLED", null, null);
            groupRepository.updateOfferStatus(locked.offerId(), "PUBLISHED", actorMember.seatsReserved());
            rideRepository.appendRideEvent(
                groupId,
                "MEMBER_CANCELLED",
                serializeMap(Map.of("memberId", actorMember.id().toString())),
                actor.id()
            );
            notifyOtherMembers(
                detail,
                actor.id(),
                "MEMBER_CANCELLED",
                Map.of("groupId", groupId.toString(), "memberId", actorMember.id().toString())
            );
            broadcaster.publishAfterCommit(groupId, "MEMBER_CANCELLED", Map.of("memberId", actorMember.id().toString()));
        }

        RideGroupDetail updated = groupRepository.findDetailById(groupId).orElseThrow();
        idempotencyService.save(actor.id(), "CANCEL_GROUP", idempotencyKey, HttpStatus.OK.value(), updated);
        return updated;
    }

    @Transactional
    public RideGroupDetail markNoShow(AuthenticatedStudent principal, UUID groupId, UUID memberId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        RideGroupDetail detail = getGroup(principal, groupId);
        var driver = requireDriver(detail, actor.id());

        var target = detail.members().stream()
            .filter(m -> m.id().equals(memberId))
            .findFirst()
            .orElseThrow(() -> new DomainException("MEMBER_NOT_FOUND", "Group member not found", HttpStatus.NOT_FOUND));
        if (target.id().equals(driver.id())) {
            throw new DomainException("VALIDATION_FAILED", "Driver cannot mark self as no-show", HttpStatus.BAD_REQUEST);
        }

        groupRepository.updateMemberStatus(groupId, target.id(), "NO_SHOW", null, null);
        rideRepository.appendRideEvent(
            groupId,
            "MEMBER_NO_SHOW",
            serializeMap(Map.of("memberId", target.id().toString())),
            actor.id()
        );
        notificationRepository.create(
            target.studentId(),
            "MEMBER_NO_SHOW",
            serializeMap(Map.of("groupId", groupId.toString()))
        );
        broadcaster.publishAfterCommit(groupId, "MEMBER_NO_SHOW", Map.of("memberId", target.id().toString()));
        return groupRepository.findDetailById(groupId).orElseThrow();
    }

    @Transactional
    public RideGroupDetail startTrip(
        AuthenticatedStudent principal,
        UUID groupId,
        String idempotencyKey
    ) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        var cached = idempotencyService.findExisting(actor.id(), "START_TRIP", idempotencyKey, RideGroupDetail.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        var locked = groupRepository.lockGroupForUpdate(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));
        RideGroupDetail detail = getGroup(principal, groupId);
        requireDriver(detail, actor.id());

        if ("IN_PROGRESS".equals(locked.status())) {
            return detail;
        }
        if (!"CONFIRMED".equals(locked.status())) {
            throw new DomainException("GROUP_NOT_CONFIRMED", "Group status is " + locked.status(), HttpStatus.CONFLICT);
        }

        Instant now = Instant.now(clock);
        groupRepository.updateGroupStatus(groupId, "IN_PROGRESS", now, null);
        groupRepository.updateOfferStatus(locked.offerId(), "IN_PROGRESS", 0);
        rideRepository.appendRideEvent(groupId, "TRIP_STARTED", "{}", actor.id());
        notifyOtherMembers(detail, actor.id(), "TRIP_STARTED", Map.of("groupId", groupId.toString()));
        broadcaster.publishAfterCommit(groupId, "TRIP_STARTED", Map.of("startedAt", now.toString()));

        RideGroupDetail updated = groupRepository.findDetailById(groupId).orElseThrow();
        idempotencyService.save(actor.id(), "START_TRIP", idempotencyKey, HttpStatus.OK.value(), updated);
        return updated;
    }

    @Transactional
    public RideGroupDetail markPickup(AuthenticatedStudent principal, UUID groupId, UUID memberId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        RideGroupDetail detail = getGroup(principal, groupId);
        requireDriver(detail, actor.id());
        if (!"IN_PROGRESS".equals(detail.status())) {
            throw new DomainException("TRIP_NOT_IN_PROGRESS", "Trip must be IN_PROGRESS to mark pickup", HttpStatus.CONFLICT);
        }
        var target = detail.members().stream()
            .filter(m -> m.id().equals(memberId) && "RIDER".equals(m.tripRole()))
            .findFirst()
            .orElseThrow(() -> new DomainException("MEMBER_NOT_FOUND", "Rider member not found", HttpStatus.NOT_FOUND));

        Instant now = Instant.now(clock);
        groupRepository.updateMemberStatus(groupId, target.id(), "PICKED_UP", now, null);
        rideRepository.appendRideEvent(groupId, "MEMBER_PICKED_UP", serializeMap(Map.of("memberId", target.id().toString())), actor.id());
        broadcaster.publishAfterCommit(groupId, "MEMBER_PICKED_UP", Map.of("memberId", target.id().toString()));
        return groupRepository.findDetailById(groupId).orElseThrow();
    }

    @Transactional
    public RideGroupDetail markDropoff(AuthenticatedStudent principal, UUID groupId, UUID memberId) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        RideGroupDetail detail = getGroup(principal, groupId);
        requireDriver(detail, actor.id());
        if (!"IN_PROGRESS".equals(detail.status())) {
            throw new DomainException("TRIP_NOT_IN_PROGRESS", "Trip must be IN_PROGRESS to mark dropoff", HttpStatus.CONFLICT);
        }
        var target = detail.members().stream()
            .filter(m -> m.id().equals(memberId) && "RIDER".equals(m.tripRole()))
            .findFirst()
            .orElseThrow(() -> new DomainException("MEMBER_NOT_FOUND", "Rider member not found", HttpStatus.NOT_FOUND));

        Instant now = Instant.now(clock);
        groupRepository.updateMemberStatus(groupId, target.id(), "DROPPED_OFF", null, now);
        rideRepository.appendRideEvent(groupId, "MEMBER_DROPPED_OFF", serializeMap(Map.of("memberId", target.id().toString())), actor.id());
        broadcaster.publishAfterCommit(groupId, "MEMBER_DROPPED_OFF", Map.of("memberId", target.id().toString()));
        return groupRepository.findDetailById(groupId).orElseThrow();
    }

    @Transactional
    public RideGroupDetail completeTrip(
        AuthenticatedStudent principal,
        UUID groupId,
        String idempotencyKey
    ) {
        StudentRecord actor = studentAccountService.requireActiveStudent(principal);
        var cached = idempotencyService.findExisting(actor.id(), "COMPLETE_TRIP", idempotencyKey, RideGroupDetail.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        var locked = groupRepository.lockGroupForUpdate(groupId)
            .orElseThrow(() -> new DomainException("GROUP_NOT_FOUND", "Ride group not found", HttpStatus.NOT_FOUND));
        RideGroupDetail detail = getGroup(principal, groupId);
        requireDriver(detail, actor.id());

        if ("COMPLETED".equals(locked.status())) {
            return detail;
        }
        if (!"IN_PROGRESS".equals(locked.status())) {
            throw new DomainException("TRIP_NOT_IN_PROGRESS", "Group status is " + locked.status(), HttpStatus.CONFLICT);
        }

        Instant now = Instant.now(clock);
        groupRepository.updateGroupStatus(groupId, "COMPLETED", null, now);
        groupRepository.updateOfferStatus(locked.offerId(), "COMPLETED", 0);
        groupRepository.disableAllSharing(groupId);

        for (var member : detail.members()) {
            if (!"CANCELLED".equals(member.memberStatus()) && !"REJECTED".equals(member.memberStatus())) {
                safetyRepository.createPendingCheckin(groupId, member.studentId(), now);
                notificationRepository.create(
                    member.studentId(),
                    "SAFE_ARRIVAL_PROMPT",
                    serializeMap(Map.of("groupId", groupId.toString(), "prompt", "Reached safely?"))
                );
            }
        }

        rideRepository.appendRideEvent(groupId, "TRIP_COMPLETED", "{}", actor.id());
        broadcaster.publishAfterCommit(groupId, "TRIP_COMPLETED", Map.of("completedAt", now.toString()));

        RideGroupDetail updated = groupRepository.findDetailById(groupId).orElseThrow();
        idempotencyService.save(actor.id(), "COMPLETE_TRIP", idempotencyKey, HttpStatus.OK.value(), updated);
        return updated;
    }

    @Transactional(readOnly = true)
    public GroupRouteView getAuthorizedRoute(AuthenticatedStudent principal, UUID groupId) {
        RideGroupDetail detail = getGroup(principal, groupId);
        var snapshot = groupRepository.findRouteSnapshot(detail.routeSnapshotId());
        if (snapshot.isPresent()) {
            var s = snapshot.get();
            return new GroupRouteView(
                s.provider(),
                s.profile(),
                s.distanceMeters(),
                s.durationSeconds(),
                s.geoJsonLineString(),
                null,
                s.fetchedAt()
            );
        }

        try {
            RoutingProvider.RouteResult live = routingProvider.getRoute(
                new RoutingProvider.RouteRequest(
                    "driving",
                    List.of(
                        new RoutingProvider.GeoPoint(detail.originLat(), detail.originLng()),
                        new RoutingProvider.GeoPoint(detail.destLat(), detail.destLng())
                    )
                )
            );
            List<List<Double>> coords = live.geometry().stream()
                .map(p -> List.of(p.longitude(), p.latitude()))
                .toList();
            return new GroupRouteView(
                live.provider(),
                live.profile(),
                (int) live.distanceMeters(),
                (int) live.durationSeconds(),
                null,
                coords,
                Instant.now(clock)
            );
        } catch (DomainException ex) {
            return new GroupRouteView("unavailable", "driving", 0, 0, null, List.of(), Instant.now(clock));
        }
    }

    private RideGroupDetail.RideGroupMemberView requireDriver(RideGroupDetail detail, UUID studentId) {
        return detail.members().stream()
            .filter(m -> m.studentId().equals(studentId) && "DRIVER".equals(m.tripRole()))
            .findFirst()
            .orElseThrow(() -> new DomainException("FORBIDDEN", "Only the ride host can perform this action", HttpStatus.FORBIDDEN));
    }

    private void notifyOtherMembers(RideGroupDetail detail, UUID actorId, String type, Map<String, Object> payload) {
        String json = serializeMap(payload);
        for (var member : detail.members()) {
            if (!member.studentId().equals(actorId)
                && !"CANCELLED".equals(member.memberStatus())
                && !"REJECTED".equals(member.memberStatus())) {
                notificationRepository.create(member.studentId(), type, json);
            }
        }
    }

    private String serializeMap(Map<String, Object> payload) {
        return objectMapper.writeValueAsString(payload);
    }

    /**
     * Authorized route geometry and road ETA view for confirmed group members.
     */
    public record GroupRouteView(
        String provider,
        String profile,
        int distanceMeters,
        int durationSeconds,
        String geoJsonLineString,
        List<List<Double>> coordinatesLngLat,
        Instant fetchedAt
    ) {
    }
}
