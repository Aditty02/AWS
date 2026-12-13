package in.routiq.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.geofencing.infrastructure.PickupPointRepository;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.NearbyOfferCandidate;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.rides.domain.RideRequestRecord;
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
 * End-to-end PostgreSQL + PostGIS integration tests for Phase 1 student, vehicle, offer, request, and spatial search.
 */
@Tag("integration")
@SpringBootTest
@Transactional
class Phase1RideMarketplaceIntegrationTest {

    @Autowired
    private StudentAccountService studentAccountService;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private RideService rideService;

    @Autowired
    private PickupPointRepository pickupPointRepository;

    @Test
    void fullPhase1OfferDiscoveryAndAuthorizationFlow() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        var driver = new AuthenticatedStudent("it-driver-" + suffix, "driver-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var rider = new AuthenticatedStudent("it-rider-" + suffix, "rider-" + suffix + "@kiit.ac.in", Set.of("STUDENT"));
        var nonKiit = new AuthenticatedStudent("it-ext-" + suffix, "outsider@gmail.com", Set.of("STUDENT"));

        assertThatThrownBy(() -> studentAccountService.requireActiveStudent(nonKiit))
            .isInstanceOf(DomainException.class)
            .extracting("code")
            .isEqualTo("DOMAIN_NOT_ALLOWED");

        var driverMe = studentAccountService.updateProfile(driver, "Driver Test", null, true);
        assertThat(driverMe.student().termsAcceptedAt()).isNotNull();

        VehicleRecord vehicle = vehicleService.register(driver, "CAR", "Test Sedan", "White", "4321", 3);
        assertThat(vehicle.verificationStatus()).isEqualTo("UNVERIFIED");

        Instant start = Instant.now().plus(2, ChronoUnit.HOURS);
        Instant end = start.plus(20, ChronoUnit.MINUTES);
        String idemKey = "offer-key-" + suffix;

        RideOfferRecord offer1 = rideService.createOffer(
            driver,
            idemKey,
            new RideService.CreateOfferCommand(
                vehicle.id(),
                20.3555, 85.8189,
                20.2682, 85.8435,
                "North Gate", "Transit Hub",
                start, end, 2, 600, "MIXED"
            )
        );
        RideOfferRecord offerReplay = rideService.createOffer(
            driver,
            idemKey,
            new RideService.CreateOfferCommand(
                vehicle.id(),
                20.3555, 85.8189,
                20.2682, 85.8435,
                "North Gate", "Transit Hub",
                start, end, 2, 600, "MIXED"
            )
        );

        assertThat(offerReplay.id()).isEqualTo(offer1.id());

        List<NearbyOfferCandidate> nearby = rideService.findNearbyOffers(
            rider,
            20.3560, 85.8195,
            20.2690, 85.8440,
            start.minus(10, ChronoUnit.MINUTES),
            end.plus(10, ChronoUnit.MINUTES),
            1000.0,
            1
        );
        assertThat(nearby).extracting(c -> c.offer().id()).contains(offer1.id());

        List<NearbyOfferCandidate> tooFar = rideService.findNearbyOffers(
            rider,
            20.5000, 85.9000,
            20.2690, 85.8440,
            start.minus(10, ChronoUnit.MINUTES),
            end.plus(10, ChronoUnit.MINUTES),
            1000.0,
            1
        );
        assertThat(tooFar).extracting(c -> c.offer().id()).doesNotContain(offer1.id());

        RideRequestRecord riderRequest = rideService.createRequest(
            rider,
            "req-" + suffix,
            new RideService.CreateRequestCommand(
                20.3560, 85.8195,
                20.2690, 85.8440,
                "Hostel Gate", "Transit Hub",
                start, end, 1, 500
            )
        );
        assertThat(rideService.getRequest(rider, riderRequest.id()).id()).isEqualTo(riderRequest.id());

        // Object-level authorization: driver cannot read rider's private request.
        assertThatThrownBy(() -> rideService.getRequest(driver, riderRequest.id()))
            .isInstanceOf(DomainException.class)
            .extracting("code")
            .isEqualTo("FORBIDDEN");

        // PostGIS pickup_points spatial lookup against seeded/fixture points.
        var nearbyPoints = pickupPointRepository.findNear(20.3555, 85.8189, 1500.0, 10);
        assertThat(nearbyPoints).isNotEmpty();
    }
}
