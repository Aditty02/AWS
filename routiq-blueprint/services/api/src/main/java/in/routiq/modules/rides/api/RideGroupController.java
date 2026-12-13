package in.routiq.modules.rides.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.rides.application.RideGroupService;
import in.routiq.modules.rides.domain.RideGroupDetail;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Confirmed ride group and active-trip lifecycle endpoints.
 */
@RestController
@RequestMapping("/api/v1/groups")
public class RideGroupController {

    private final RideGroupService rideGroupService;

    public RideGroupController(RideGroupService rideGroupService) {
        this.rideGroupService = rideGroupService;
    }

    @GetMapping("/mine")
    public List<RideGroupDetail> listMyGroups(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return rideGroupService.listMyGroups(principal);
    }

    @GetMapping("/{groupId}")
    public RideGroupDetail getGroup(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        return rideGroupService.getGroup(principal, groupId);
    }

    @PostMapping("/{groupId}/cancel")
    public RideGroupDetail cancelParticipation(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return rideGroupService.cancelParticipation(principal, groupId, idempotencyKey);
    }

    @PostMapping("/{groupId}/members/{memberId}/no-show")
    public RideGroupDetail markNoShow(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @PathVariable UUID memberId
    ) {
        return rideGroupService.markNoShow(principal, groupId, memberId);
    }

    @PostMapping("/{groupId}/start")
    public RideGroupDetail startTrip(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return rideGroupService.startTrip(principal, groupId, idempotencyKey);
    }

    @PostMapping("/{groupId}/members/{memberId}/pickup")
    public RideGroupDetail markPickup(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @PathVariable UUID memberId
    ) {
        return rideGroupService.markPickup(principal, groupId, memberId);
    }

    @PostMapping("/{groupId}/members/{memberId}/dropoff")
    public RideGroupDetail markDropoff(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @PathVariable UUID memberId
    ) {
        return rideGroupService.markDropoff(principal, groupId, memberId);
    }

    @PostMapping("/{groupId}/complete")
    public RideGroupDetail completeTrip(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return rideGroupService.completeTrip(principal, groupId, idempotencyKey);
    }

    @GetMapping("/{groupId}/route")
    public RideGroupService.GroupRouteView getRoute(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID groupId
    ) {
        return rideGroupService.getAuthorizedRoute(principal, groupId);
    }
}
