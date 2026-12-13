package in.routiq.modules.rides.application;

import in.routiq.common.DomainException;
import in.routiq.common.IdempotencyService;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.rides.domain.NearbyOfferCandidate;
import in.routiq.modules.rides.domain.RideOfferRecord;
import in.routiq.modules.rides.domain.RideRequestRecord;
import in.routiq.modules.rides.infrastructure.RideRepository;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import in.routiq.modules.vehicles.domain.VehicleRecord;
import in.routiq.modules.vehicles.infrastructure.VehicleRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for publishing ride offers, creating ride requests, and PostGIS nearby discovery.
 */
@Service
public class RideService {

    private static final Set<String> ALLOWED_GROUP_PREFS = Set.of("MIXED", "WOMEN_ONLY", "MEN_ONLY");

    private final StudentAccountService studentAccountService;
    private final VehicleRepository vehicleRepository;
    private final RideRepository rideRepository;
    private final IdempotencyService idempotencyService;
    private final Clock clock;

    public RideService(
        StudentAccountService studentAccountService,
        VehicleRepository vehicleRepository,
        RideRepository rideRepository,
        IdempotencyService idempotencyService,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.vehicleRepository = vehicleRepository;
        this.rideRepository = rideRepository;
        this.idempotencyService = idempotencyService;
        this.clock = clock;
    }

    @Transactional
    public RideOfferRecord createOffer(
        AuthenticatedStudent principal,
        String idempotencyKey,
        CreateOfferCommand cmd
    ) {
        StudentRecord driver = studentAccountService.requireActiveStudent(principal);
        var existing = idempotencyService.findExisting(
            driver.id(), "CREATE_RIDE_OFFER", idempotencyKey, RideOfferRecord.class
        );
        if (existing.isPresent()) {
            return existing.get();
        }

        validateCoordinates(cmd.originLat(), cmd.originLng());
        validateCoordinates(cmd.destLat(), cmd.destLng());
        validateWindow(cmd.departureStart(), cmd.departureEnd());

        VehicleRecord vehicle = vehicleRepository.findByIdAndOwner(cmd.vehicleId(), driver.id())
            .orElseThrow(() -> new DomainException("VEHICLE_NOT_FOUND", "Vehicle not found for current student", HttpStatus.NOT_FOUND));

        if (cmd.seatsTotal() > vehicle.seatCapacity()) {
            throw new DomainException(
                "SEAT_CAPACITY_EXCEEDED",
                "Offered seats exceed registered vehicle capacity",
                HttpStatus.BAD_REQUEST
            );
        }

        String pref = cmd.groupPreference() == null ? "MIXED" : cmd.groupPreference().trim().toUpperCase();
        if (!ALLOWED_GROUP_PREFS.contains(pref)) {
            throw new DomainException("VALIDATION_FAILED", "Unsupported groupPreference", HttpStatus.BAD_REQUEST);
        }

        RideOfferRecord created = rideRepository.createPublishedOffer(
            driver.id(),
            vehicle.id(),
            cmd.originLat(),
            cmd.originLng(),
            cmd.destLat(),
            cmd.destLng(),
            cmd.originLabel().trim(),
            cmd.destinationLabel().trim(),
            cmd.departureStart(),
            cmd.departureEnd(),
            cmd.seatsTotal(),
            cmd.maxDetourSeconds(),
            pref
        );

        rideRepository.appendRideEvent(created.id(), "OFFER_PUBLISHED", "{}", driver.id());
        idempotencyService.save(driver.id(), "CREATE_RIDE_OFFER", idempotencyKey, HttpStatus.CREATED.value(), created);
        return created;
    }

    @Transactional(readOnly = true)
    public List<RideOfferRecord> listMyOffers(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return rideRepository.findOffersByDriver(student.id());
    }

    @Transactional(readOnly = true)
    public RideOfferRecord getOffer(AuthenticatedStudent principal, UUID offerId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        RideOfferRecord offer = rideRepository.findOfferById(offerId)
            .orElseThrow(() -> new DomainException("OFFER_NOT_FOUND", "Ride offer not found", HttpStatus.NOT_FOUND));
        if (!"PUBLISHED".equals(offer.status()) && !offer.driverStudentId().equals(student.id())) {
            throw new DomainException("FORBIDDEN", "Not authorized to view this ride offer", HttpStatus.FORBIDDEN);
        }
        return offer;
    }

    @Transactional(readOnly = true)
    public List<NearbyOfferCandidate> findNearbyOffers(
        AuthenticatedStudent principal,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        Instant windowStart,
        Instant windowEnd,
        double radiusMeters,
        int seatsNeeded
    ) {
        return findNearbyOffers(
            principal,
            originLat,
            originLng,
            destLat,
            destLng,
            windowStart,
            windowEnd,
            radiusMeters,
            seatsNeeded,
            null
        );
    }

    @Transactional(readOnly = true)
    public List<NearbyOfferCandidate> findNearbyOffers(
        AuthenticatedStudent principal,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        Instant windowStart,
        Instant windowEnd,
        double radiusMeters,
        int seatsNeeded,
        Integer preferredWheelerCount
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        validateCoordinates(originLat, originLng);
        validateCoordinates(destLat, destLng);
        if (!windowEnd.isAfter(windowStart)) {
            throw new DomainException("VALIDATION_FAILED", "windowEnd must be after windowStart", HttpStatus.BAD_REQUEST);
        }
        validateWheelerCount(preferredWheelerCount);

        double clampedRadius = Math.min(Math.max(radiusMeters, 100.0), 25000.0);
        int clampedSeats = Math.min(Math.max(seatsNeeded, 1), 8);

        return rideRepository.findNearbyPublishedOffers(
            originLat,
            originLng,
            destLat,
            destLng,
            windowStart,
            windowEnd,
            clampedRadius,
            clampedSeats,
            preferredWheelerCount,
            student.id()
        );
    }

    @Transactional
    public RideRequestRecord createRequest(
        AuthenticatedStudent principal,
        String idempotencyKey,
        CreateRequestCommand cmd
    ) {
        var me = studentAccountService.getMe(principal);
        StudentRecord rider = me.student();
        var existing = idempotencyService.findExisting(
            rider.id(), "CREATE_RIDE_REQUEST", idempotencyKey, RideRequestRecord.class
        );
        if (existing.isPresent()) {
            return existing.get();
        }

        validateCoordinates(cmd.originLat(), cmd.originLng());
        validateCoordinates(cmd.destLat(), cmd.destLng());
        validateWindow(cmd.windowStart(), cmd.windowEnd());

        Integer effectiveWheeler = cmd.preferredWheelerCount() != null
            ? cmd.preferredWheelerCount()
            : me.profile().preferredWheelerCount();
        validateWheelerCount(effectiveWheeler);

        RideRequestRecord created = rideRepository.createActiveRequest(
            rider.id(),
            cmd.originLat(),
            cmd.originLng(),
            cmd.destLat(),
            cmd.destLng(),
            cmd.originLabel().trim(),
            cmd.destinationLabel().trim(),
            cmd.windowStart(),
            cmd.windowEnd(),
            cmd.seatsNeeded(),
            cmd.maxWalkMeters(),
            effectiveWheeler
        );

        rideRepository.appendRideEvent(created.id(), "REQUEST_CREATED", "{}", rider.id());
        idempotencyService.save(rider.id(), "CREATE_RIDE_REQUEST", idempotencyKey, HttpStatus.CREATED.value(), created);
        return created;
    }

    @Transactional(readOnly = true)
    public List<RideRequestRecord> listMyRequests(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return rideRepository.findRequestsByRider(student.id());
    }

    @Transactional(readOnly = true)
    public RideRequestRecord getRequest(AuthenticatedStudent principal, UUID requestId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        RideRequestRecord request = rideRepository.findRequestById(requestId)
            .orElseThrow(() -> new DomainException("REQUEST_NOT_FOUND", "Ride request not found", HttpStatus.NOT_FOUND));
        if (!request.riderStudentId().equals(student.id())) {
            throw new DomainException("FORBIDDEN", "Not authorized to view this ride request", HttpStatus.FORBIDDEN);
        }
        return request;
    }

    private void validateCoordinates(double lat, double lng) {
        try {
            new RoutingProvider.GeoPoint(lat, lng);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("VALIDATION_FAILED", ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    private void validateWindow(Instant start, Instant end) {
        if (!end.isAfter(start)) {
            throw new DomainException("VALIDATION_FAILED", "Departure window end must be after start", HttpStatus.BAD_REQUEST);
        }
        if (!end.isAfter(Instant.now(clock))) {
            throw new DomainException("OFFER_EXPIRED", "Departure window cannot be in the past", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateWheelerCount(Integer preferredWheelerCount) {
        if (preferredWheelerCount != null && (preferredWheelerCount < 2 || preferredWheelerCount > 8)) {
            throw new DomainException("VALIDATION_FAILED", "preferredWheelerCount must be between 2 and 8", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Command for creating and publishing a ride offer.
     */
    public record CreateOfferCommand(
        UUID vehicleId,
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        String originLabel,
        String destinationLabel,
        Instant departureStart,
        Instant departureEnd,
        int seatsTotal,
        int maxDetourSeconds,
        String groupPreference
    ) {
    }

    /**
     * Command for creating a passenger ride request.
     */
    public record CreateRequestCommand(
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        String originLabel,
        String destinationLabel,
        Instant windowStart,
        Instant windowEnd,
        int seatsNeeded,
        int maxWalkMeters,
        Integer preferredWheelerCount
    ) {
        public CreateRequestCommand(
            double originLat,
            double originLng,
            double destLat,
            double destLng,
            String originLabel,
            String destinationLabel,
            Instant windowStart,
            Instant windowEnd,
            int seatsNeeded,
            int maxWalkMeters
        ) {
            this(originLat, originLng, destLat, destLng, originLabel, destinationLabel, windowStart, windowEnd, seatsNeeded, maxWalkMeters, null);
        }
    }
}
