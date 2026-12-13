package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.analytics.application.AnalyticsService;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.location.application.LocationService;
import in.routiq.modules.matching.application.MatchingService;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.matching.infrastructure.MatchProposalRepository;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.application.RideGroupService;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.timetable.application.TimetableService;
import in.routiq.modules.vehicles.application.VehicleService;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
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
 * PostgreSQL + PostGIS integration tests for wheeler filtering, timetable autopilot,
 * missed-class rescue, route deviation debounce, heatmap privacy threshold, and Green score.
 */
@Tag("integration")
@SpringBootTest
@Transactional
class Phase4DifferentiatorsIntegrationTest {

    @Autowired
    private StudentAccountService studentAccountService;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private RideService rideService;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private MatchProposalRepository proposalRepository;

    @Autowired
    private RideGroupService rideGroupService;

    @Autowired
    private LocationService locationService;

    @Autowired
    private TimetableService timetableService;

    @Autowired
    private AnalyticsService analyticsService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void wheelerFilteringTimetableRescueHeatmapPrivacyDeviationAndGreenScoreWorkEndToEnd() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var driver2w = new AuthenticatedStudent("p4-d2-" + suffix, "d2-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var driver3w = new AuthenticatedStudent("p4-d3-" + suffix, "d3-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var rider = new AuthenticatedStudent("p4-r-" + suffix, "r-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));

        studentAccountService.requireActiveStudent(driver2w);
        studentAccountService.requireActiveStudent(driver3w);
        var riderStudent = studentAccountService.requireActiveStudent(rider);

        VehicleRecord twoWheeler = vehicleService.register(driver2w, "TWO_WHEELER", null, "Scooter", "Black", "2020", 1);
        VehicleRecord threeWheeler = vehicleService.register(driver3w, "THREE_WHEELER", null, "Auto", "Yellow", "3030", 2);
        assertThat(twoWheeler.wheelerCount()).isEqualTo(2);
        assertThat(threeWheeler.wheelerCount()).isEqualTo(3);

        LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);
        timetableService.addEntry(
            rider, tomorrow.getDayOfWeek().getValue(), LocalTime.of(9, 0), LocalTime.of(10, 30),
            "Asia/Kolkata", "Campus 15", 20.2682, 85.8435, "CS-101"
        );

        ZonedDateTime depZdt = ZonedDateTime.of(tomorrow, LocalTime.of(8, 30), ZoneId.of("Asia/Kolkata"));
        Instant depStart = depZdt.toInstant();
        Instant depEnd = depStart.plus(20, ChronoUnit.MINUTES);

        RideOfferRecord offer2w = rideService.createOffer(
            driver2w, "p4-o2-" + suffix,
            new RideService.CreateOfferCommand(
                twoWheeler.id(), 20.3555, 85.8189, 20.2682, 85.8435,
                "North Gate", "Campus 15", depStart, depEnd, 1, 600, "MIXED"
            )
        );
        RideOfferRecord offer3w = rideService.createOffer(
            driver3w, "p4-o3-" + suffix,
            new RideService.CreateOfferCommand(
                threeWheeler.id(), 20.3555, 85.8189, 20.2682, 85.8435,
                "North Gate", "Campus 15", depStart, depEnd, 2, 600, "MIXED"
            )
        );

        // Rider prefers 3-wheeler: nearby & autopilot must exclude 2-wheeler and return 3-wheeler.
        studentAccountService.updatePreferences(rider, null, "MIXED", 3, "{}");
        var autopilot = timetableService.suggestAutopilotForDate(rider, tomorrow, 20.3555, 85.8189, 2000.0);
        assertThat(autopilot).hasSize(1);
        assertThat(autopilot.getFirst().candidateOffers())
            .extracting(c -> c.offer().id())
            .contains(offer3w.id())
            .doesNotContain(offer2w.id());

        // Rider accepts 3-wheeler offer -> confirmed group + locked fare policy.
        rideService.createRequest(
            rider, "p4-req-" + suffix,
            new RideService.CreateRequestCommand(
                20.3556, 85.8190, 20.2683, 85.8436, "North Gate", "Campus 15", depStart, depEnd, 1, 500, 3
            )
        );
        List<MatchProposalRecord> proposals = matchingService.searchAndPropose(driver3w, offer3w.id(), 3000.0);
        MatchProposalRecord prop = proposals.stream()
            .filter(p -> p.riderStudentId().equals(riderStudent.id()))
            .findFirst().orElseThrow();
        assertThat(prop.estimatedCostCapInr()).isNotNull();

        matchingService.acceptProposal(driver3w, prop.id(), "p4-dacc-" + suffix);
        MatchProposalRecord confirmed = matchingService.acceptProposal(rider, prop.id(), "p4-racc-" + suffix);
        UUID groupId = confirmed.confirmedGroupId();

        // Missed-class rescue without confirmLeaveExistingGroup=true must NOT modify confirmed group.
        Instant rescueStart = depStart.plus(2, ChronoUnit.HOURS);
        Instant rescueEnd = rescueStart.plus(20, ChronoUnit.MINUTES);
        var rescuePreview = timetableService.rescueMissedClass(
            rider, "p4-rsc1-" + suffix,
            new TimetableService.RescueCommand(
                20.3555, 85.8189, 20.2682, 85.8435, "North Gate", "Campus 15",
                rescueStart, rescueEnd, 1, 500, 3000.0, 3, groupId, false
            )
        );
        assertThat(rescuePreview.requiresGroupChangeConfirmation()).isTrue();
        assertThat(rideGroupService.getGroup(rider, groupId).status()).isEqualTo("CONFIRMED");

        // Attach a straight route snapshot along longitude 85.8189..85.8435 and test 3-sample deviation alert.
        UUID snapshotId = proposalRepository.insertRouteSnapshot(
            new RoutingProvider.RouteResult(
                "mapbox", "driving", 10000L, 900L,
                List.of(new RoutingProvider.GeoPoint(20.3555, 85.8189), new RoutingProvider.GeoPoint(20.2682, 85.8435)),
                "hash-" + suffix
            ),
            Instant.now()
        );
        jdbcTemplate.update("UPDATE ride_groups SET route_snapshot_id = ? WHERE id = ?", snapshotId, groupId);

        rideGroupService.startTrip(driver3w, groupId, "p4-start-" + suffix);
        Instant t = Instant.now();

        // 1 noisy off-route ping (accuracy 120m > 75m) -> must NOT trigger alert.
        var noisy = locationService.submitPing(driver3w, groupId, 20.3650, 85.8300, 120.0f, 1L, t.minusSeconds(25));
        assertThat(noisy.routeDeviationAlertActive()).isFalse();

        // 3 consecutive high-quality off-route pings (~1km off route) -> triggers alert on 3rd.
        assertThat(locationService.submitPing(driver3w, groupId, 20.3650, 85.8300, 10.0f, 2L, t.minusSeconds(20)).routeDeviationAlertActive()).isFalse();
        assertThat(locationService.submitPing(driver3w, groupId, 20.3652, 85.8302, 10.0f, 3L, t.minusSeconds(15)).routeDeviationAlertActive()).isFalse();
        assertThat(locationService.submitPing(driver3w, groupId, 20.3654, 85.8304, 10.0f, 4L, t.minusSeconds(10)).routeDeviationAlertActive()).isTrue();
        assertThat(notificationRepository.findRecentByRecipient(riderStudent.id()))
            .anyMatch(n -> "ROUTE_DEVIATION_REVIEW".equals(n.notificationType()));

        locationService.dismissDeviationAlert(rider, groupId);
        assertThat(rideGroupService.getGroup(rider, groupId).deviationAlertActive()).isFalse();

        // Complete trip and verify Green score estimate.
        rideGroupService.completeTrip(driver3w, groupId, "p4-comp-" + suffix);
        var greenScore = analyticsService.getMyGreenScore(rider);
        assertThat(greenScore.isEstimate()).isTrue();
        assertThat(greenScore.completedSharedTrips()).isGreaterThanOrEqualTo(1);
        assertThat(greenScore.sharedKilometersEstimate()).isGreaterThanOrEqualTo(10.0);

        // Demand heatmap privacy check: 3 requests in sparse cell suppressed; 5 requests in dense cell returned.
        Instant hmStart = Instant.now().plus(5, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS);
        Instant hmEnd = hmStart.plus(30, ChronoUnit.MINUTES);
        for (int i = 0; i < 3; i++) {
            rideService.createRequest(
                rider, "hm-sparse-" + i + "-" + suffix,
                new RideService.CreateRequestCommand(20.1100, 85.6100, 20.2682, 85.8435, "Sparse", "Campus", hmStart, hmEnd, 1, 500)
            );
        }
        for (int i = 0; i < 5; i++) {
            rideService.createRequest(
                rider, "hm-dense-" + i + "-" + suffix,
                new RideService.CreateRequestCommand(20.4100, 85.9100, 20.2682, 85.8435, "Dense", "Campus", hmStart, hmEnd, 1, 500)
            );
        }
        var heatmap = analyticsService.getDemandHeatmap();
        assertThat(heatmap.minBucketThreshold()).isEqualTo(5);
        assertThat(heatmap.buckets()).noneMatch(b -> Math.abs(b.cellLat() - 20.11) < 0.02);
        assertThat(heatmap.buckets()).anyMatch(b -> Math.abs(b.cellLat() - 20.41) < 0.02 && b.requestCount() >= 5);
    }
}
