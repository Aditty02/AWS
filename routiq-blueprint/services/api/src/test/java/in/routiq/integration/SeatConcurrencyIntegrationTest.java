package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.matching.application.MatchingService;
import in.routiq.modules.matching.domain.MatchProposalRecord;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.vehicles.application.VehicleService;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Concurrency proof: when two riders compete simultaneously for the final seat,
 * PostgreSQL row locking (SELECT ... FOR UPDATE) guarantees exactly one succeeds.
 */
@Tag("integration")
@SpringBootTest
class SeatConcurrencyIntegrationTest {

    @Autowired
    private StudentAccountService studentAccountService;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private RideService rideService;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentFinalSeatAcceptAllowsExactlyOneRider() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var driver = new AuthenticatedStudent("cc-driver-" + suffix, "cc-d-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var rider1 = new AuthenticatedStudent("cc-r1-" + suffix, "cc-r1-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var rider2 = new AuthenticatedStudent("cc-r2-" + suffix, "cc-r2-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));

        studentAccountService.requireActiveStudent(driver);
        studentAccountService.requireActiveStudent(rider1);
        studentAccountService.requireActiveStudent(rider2);

        VehicleRecord vehicle = vehicleService.register(driver, "CAR", "Concurrency Car", "Blue", "9999", 1);
        Instant start = Instant.now().plus(3, ChronoUnit.HOURS);
        Instant end = start.plus(20, ChronoUnit.MINUTES);

        RideOfferRecord offer = rideService.createOffer(
            driver,
            "cc-offer-" + suffix,
            new RideService.CreateOfferCommand(
                vehicle.id(), 20.3555, 85.8189, 20.2682, 85.8435,
                "North Gate", "Transit Hub", start, end, 1, 600, "MIXED"
            )
        );

        rideService.createRequest(
            rider1,
            "cc-req1-" + suffix,
            new RideService.CreateRequestCommand(
                20.3556, 85.8190, 20.2683, 85.8436,
                "North Gate", "Transit Hub", start, end, 1, 600
            )
        );
        rideService.createRequest(
            rider2,
            "cc-req2-" + suffix,
            new RideService.CreateRequestCommand(
                20.3557, 85.8191, 20.2684, 85.8437,
                "North Gate", "Transit Hub", start, end, 1, 600
            )
        );

        List<MatchProposalRecord> proposals = matchingService.searchAndPropose(driver, offer.id(), 3000.0);
        assertThat(proposals).hasSizeGreaterThanOrEqualTo(2);

        MatchProposalRecord p1 = proposals.stream()
            .filter(p -> p.riderDisplayName().contains("cc-r1-" + suffix))
            .findFirst().orElseThrow();
        MatchProposalRecord p2 = proposals.stream()
            .filter(p -> p.riderDisplayName().contains("cc-r2-" + suffix))
            .findFirst().orElseThrow();

        // Driver pre-accepts both proposals; now both riders race for the single remaining seat.
        matchingService.acceptProposal(driver, p1.id(), "drv-acc-1-" + suffix);
        matchingService.acceptProposal(driver, p2.id(), "drv-acc-2-" + suffix);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> race1 = () -> attemptAccept(rider1, p1.id(), "race-1-" + suffix, ready, go);
            Callable<Boolean> race2 = () -> attemptAccept(rider2, p2.id(), "race-2-" + suffix, ready, go);

            Future<Boolean> f1 = pool.submit(race1);
            Future<Boolean> f2 = pool.submit(race2);
            ready.await();
            go.countDown();

            boolean s1 = f1.get();
            boolean s2 = f2.get();
            assertThat(s1 ^ s2).isTrue();
        }

        Integer seatsRemaining = jdbcTemplate.queryForObject(
            "SELECT seats_available FROM ride_offers WHERE id = ?",
            Integer.class,
            offer.id()
        );
        assertThat(seatsRemaining).isZero();
    }

    private boolean attemptAccept(
        AuthenticatedStudent rider,
        UUID proposalId,
        String idemKey,
        CountDownLatch ready,
        CountDownLatch go
    ) throws InterruptedException {
        ready.countDown();
        go.await();
        try {
            MatchProposalRecord res = matchingService.acceptProposal(rider, proposalId, idemKey);
            return "CONFIRMED".equals(res.status());
        } catch (Exception ex) {
            return false;
        }
    }
}
