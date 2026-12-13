package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.location.application.LocationService;
import in.routiq.modules.matching.application.MatchingService;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.rides.application.RideGroupService;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.safety.application.SafetyService;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.vehicles.application.VehicleService;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies IDOR protections on ride groups, live location pings/feeds, and safety reports.
 */
@Tag("integration")
@SpringBootTest
@Transactional
class IdorAuthorizationIntegrationTest {

    @Autowired
    private StudentAccountService studentAccountService;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private RideService rideService;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private RideGroupService rideGroupService;

    @Autowired
    private LocationService locationService;

    @Autowired
    private SafetyService safetyService;

    @Test
    void cancelledRiderAndOutsiderAreBlockedFromGroupLocationsPingsAndSafetyReports() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var driver = new AuthenticatedStudent("idor-drv-" + suffix, "idrv-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var cancelledRider = new AuthenticatedStudent("idor-cr-" + suffix, "icr-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var activeRider = new AuthenticatedStudent("idor-ar-" + suffix, "iar-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var outsider = new AuthenticatedStudent("idor-out-" + suffix, "iout-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));

        var driverStudent = studentAccountService.requireActiveStudent(driver);
        var cancelledRiderStudent = studentAccountService.requireActiveStudent(cancelledRider);
        var activeRiderStudent = studentAccountService.requireActiveStudent(activeRider);
        studentAccountService.requireActiveStudent(outsider);

        VehicleRecord vehicle = vehicleService.register(driver, "CAR", "Hatchback", "White", "9012", 4);
        Instant start = Instant.now().plus(2, ChronoUnit.HOURS);
        Instant end = start.plus(25, ChronoUnit.MINUTES);

        RideOfferRecord offer = rideService.createOffer(
            driver,
            "idor-o-" + suffix,
            new RideService.CreateOfferCommand(
                vehicle.id(), 20.3555, 85.8189, 20.2682, 85.8435,
                "North Gate", "Transit Hub", start, end, 3, 600, "MIXED"
            )
        );
        rideService.createRequest(
            cancelledRider,
            "idor-r1-" + suffix,
            new RideService.CreateRequestCommand(
                20.3556, 85.8190, 20.2683, 85.8436,
                "North Gate", "Transit Hub", start, end, 1, 600
            )
        );
        rideService.createRequest(
            activeRider,
            "idor-r2-" + suffix,
            new RideService.CreateRequestCommand(
                20.3557, 85.8191, 20.2684, 85.8437,
                "North Gate", "Transit Hub", start, end, 1, 600
            )
        );

        List<MatchProposalRecord> proposals = matchingService.searchAndPropose(driver, offer.id(), 3000.0);
        MatchProposalRecord cancelledProposal = proposals.stream()
            .filter(p -> p.riderStudentId().equals(cancelledRiderStudent.id()))
            .findFirst().orElseThrow();
        MatchProposalRecord activeProposal = proposals.stream()
            .filter(p -> p.riderStudentId().equals(activeRiderStudent.id()))
            .findFirst().orElseThrow();

        matchingService.acceptProposal(driver, cancelledProposal.id(), "idor-da1-" + suffix);
        MatchProposalRecord confirmed = matchingService.acceptProposal(cancelledRider, cancelledProposal.id(), "idor-ra1-" + suffix);
        UUID groupId = confirmed.confirmedGroupId();
        assertThat(groupId).isNotNull();

        matchingService.acceptProposal(driver, activeProposal.id(), "idor-da2-" + suffix);
        matchingService.acceptProposal(activeRider, activeProposal.id(), "idor-ra2-" + suffix);

        // First rider cancels participation before trip start.
        rideGroupService.cancelParticipation(cancelledRider, groupId, "idor-cancel-" + suffix);

        // Cancelled rider cannot read group or live locations.
        assertThatThrownBy(() -> rideGroupService.getGroup(cancelledRider, groupId))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");
        assertThatThrownBy(() -> locationService.getLatestLocations(cancelledRider, groupId))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");

        // Driver starts trip with remaining active rider.
        rideGroupService.startTrip(driver, groupId, "idor-start-" + suffix);

        // Cancelled rider still cannot submit pings or read live locations while trip is IN_PROGRESS.
        assertThatThrownBy(() -> locationService.submitPing(cancelledRider, groupId, 20.3555, 85.8189, 10.0f, 1L, Instant.now()))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");
        assertThatThrownBy(() -> locationService.getLatestLocations(cancelledRider, groupId))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");

        // Active rider retains full location access.
        assertThat(locationService.submitPing(activeRider, groupId, 20.3555, 85.8189, 10.0f, 1L, Instant.now()).accepted())
            .isTrue();
        assertThat(locationService.getLatestLocations(activeRider, groupId)).isNotEmpty();

        // Outsider cannot attach safety reports to an unrelated group.
        assertThatThrownBy(() -> safetyService.submitReport(outsider, driverStudent.id(), groupId, "OTHER", "Spoofed group"))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");
    }
}
