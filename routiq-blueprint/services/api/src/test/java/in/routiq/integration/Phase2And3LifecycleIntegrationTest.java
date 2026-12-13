package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.routiq.common.DomainException;
import in.routiq.common.RetentionCleanupScheduler;
import in.routiq.modules.admin.application.AdminService;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.location.application.LocationService;
import in.routiq.modules.matching.application.MatchingService;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.application.RideGroupService;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.RideGroupDetail;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * End-to-end Phase 2 & Phase 3 integration proof against PostgreSQL 19 + PostGIS 3.7.
 */
@Tag("integration")
@SpringBootTest
@Transactional
class Phase2And3LifecycleIntegrationTest {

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

    @Autowired
    private AdminService adminService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private RetentionCleanupScheduler cleanupScheduler;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void fullMatchingGroupActiveTripPingsGeofenceAndSafeArrivalLifecycle() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var driver = new AuthenticatedStudent("p23-drv-" + suffix, "drv-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var rider = new AuthenticatedStudent("p23-rdr-" + suffix, "rdr-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var outsider = new AuthenticatedStudent("p23-out-" + suffix, "out-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var admin = new AuthenticatedStudent("p23-adm-" + suffix, "adm-" + suffix + "@kiit.ac.in", Set.of("STUDENT", "ADMIN"));

        var driverStudent = studentAccountService.requireActiveStudent(driver);
        var riderStudent = studentAccountService.requireActiveStudent(rider);
        studentAccountService.requireActiveStudent(outsider);
        var adminStudent = studentAccountService.requireActiveStudent(admin);
        jdbcTemplate.update("UPDATE students SET role = 'ADMIN' WHERE id = ?", adminStudent.id());

        // Admin verifies a curated pickup point with audit log.
        UUID verifiedPickupId = adminService.createVerifiedPickupPoint(
            admin, "Verified Gate " + suffix, 20.3555, 85.8189, "field_survey", "Near main gate", "06:00-22:00"
        );
        assertThat(verifiedPickupId).isNotNull();

        VehicleRecord vehicle = vehicleService.register(driver, "CAR", "Hatchback", "Silver", "1234", 3);
        Instant start = Instant.now().plus(2, ChronoUnit.HOURS);
        Instant end = start.plus(20, ChronoUnit.MINUTES);

        RideOfferRecord offer = rideService.createOffer(
            driver,
            "p23-o-" + suffix,
            new RideService.CreateOfferCommand(
                vehicle.id(), 20.3555, 85.8189, 20.2682, 85.8435,
                "North Gate", "Transit Hub", start, end, 2, 600, "MIXED"
            )
        );
        rideService.createRequest(
            rider,
            "p23-r-" + suffix,
            new RideService.CreateRequestCommand(
                20.3556, 85.8190, 20.2683, 85.8436,
                "North Gate", "Transit Hub", start, end, 1, 600
            )
        );

        List<MatchProposalRecord> proposals = matchingService.searchAndPropose(driver, offer.id(), 3000.0);
        MatchProposalRecord proposal = proposals.stream()
            .filter(p -> p.riderStudentId().equals(riderStudent.id()))
            .findFirst().orElseThrow();

        // Outsider cannot view or accept proposal.
        assertThatThrownBy(() -> matchingService.getProposal(outsider, proposal.id()))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("FORBIDDEN");

        MatchProposalRecord driverAcc = matchingService.acceptProposal(driver, proposal.id(), "d-acc-" + suffix);
        assertThat(driverAcc.status()).isEqualTo("ACCEPTED_BY_DRIVER");

        MatchProposalRecord confirmed = matchingService.acceptProposal(rider, proposal.id(), "r-acc-" + suffix);
        assertThat(confirmed.status()).isEqualTo("CONFIRMED");
        UUID groupId = confirmed.confirmedGroupId();
        assertThat(groupId).isNotNull();

        // Outsider cannot read group or locations.
        assertThatThrownBy(() -> rideGroupService.getGroup(outsider, groupId))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("NOT_GROUP_MEMBER");

        // Pre-trip pings rejected before IN_PROGRESS.
        assertThatThrownBy(() -> locationService.submitPing(driver, groupId, 20.3555, 85.8189, 10.0f, 1L, Instant.now()))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("LOCATION_SHARING_NOT_ACTIVE");

        // Driver starts trip.
        RideGroupDetail started = rideGroupService.startTrip(driver, groupId, "start-" + suffix);
        assertThat(started.status()).isEqualTo("IN_PROGRESS");

        // Rider submits ping inside verified pickup geofence.
        var pingReceipt = locationService.submitPing(rider, groupId, 20.3555, 85.8189, 12.0f, 1L, Instant.now());
        assertThat(pingReceipt.accepted()).isTrue();
        assertThat(pingReceipt.withinPickupGeofence()).isTrue();

        var latestLocations = locationService.getLatestLocations(driver, groupId);
        assertThat(latestLocations).anyMatch(m -> m.studentId().equals(riderStudent.id()) && "LIVE".equals(m.freshness()));

        // Driver marks pickup, dropoff, and completes trip.
        UUID riderMemberId = started.members().stream()
            .filter(m -> m.studentId().equals(riderStudent.id()))
            .findFirst().orElseThrow().id();
        rideGroupService.markPickup(driver, groupId, riderMemberId);
        rideGroupService.markDropoff(driver, groupId, riderMemberId);
        RideGroupDetail completed = rideGroupService.completeTrip(driver, groupId, "comp-" + suffix);
        assertThat(completed.status()).isEqualTo("COMPLETED");

        // Safe-arrival prompt created and rider confirms safety.
        assertThat(safetyService.getCheckinStatus(rider, groupId).outcome()).isEqualTo("PENDING");
        assertThat(safetyService.respondSafeArrival(rider, groupId, "SAFE_CONFIRMED").outcome())
            .isEqualTo("SAFE_CONFIRMED");

        // Notifications persisted for driver/rider.
        assertThat(notificationRepository.findRecentByRecipient(riderStudent.id())).isNotEmpty();

        // Cleanup removes expired location pings.
        jdbcTemplate.update("UPDATE location_pings SET expires_at = now() - interval '1 hour' WHERE group_id = ?", groupId);
        cleanupScheduler.cleanupExpiredTransientData();
        Integer remainingPings = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM location_pings WHERE group_id = ?",
            Integer.class,
            groupId
        );
        assertThat(remainingPings).isZero();

        // Non-admin student cannot call AdminService.
        assertThatThrownBy(() -> adminService.listReports(driver))
            .isInstanceOf(DomainException.class)
            .extracting("code").isEqualTo("FORBIDDEN");

        // Driver submits report and blocks rider (persisted).
        safetyService.submitReport(driver, riderStudent.id(), groupId, "LATE_ARRIVAL", "Test report");
        safetyService.blockStudent(driver, riderStudent.id());
        assertThat(safetyService.listBlockedStudents(driver)).contains(riderStudent.id());
        assertThat(driverStudent.id()).isNotNull();
    }
}
