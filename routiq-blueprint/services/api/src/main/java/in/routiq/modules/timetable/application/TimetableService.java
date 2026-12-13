package in.routiq.modules.timetable.application;

import in.routiq.common.DomainException;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.notifications.infrastructure.NotificationRepository;
import in.routiq.modules.rides.application.RideGroupService;
import in.routiq.modules.rides.application.RideService;
import in.routiq.modules.rides.domain.NearbyOfferCandidate;
import in.routiq.modules.rides.domain.RideRequestRecord;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentRecord;
import in.routiq.modules.timetable.domain.TimetableEntryRecord;
import in.routiq.modules.timetable.infrastructure.TimetableRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Class-time autopilot (evening timetable suggestions) and missed-class rescue service.
 */
@Service
public class TimetableService {

    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Kolkata");

    private final StudentAccountService studentAccountService;
    private final TimetableRepository timetableRepository;
    private final RideService rideService;
    private final RideGroupService rideGroupService;
    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TimetableService(
        StudentAccountService studentAccountService,
        TimetableRepository timetableRepository,
        RideService rideService,
        RideGroupService rideGroupService,
        NotificationRepository notificationRepository,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.studentAccountService = studentAccountService;
        this.timetableRepository = timetableRepository;
        this.rideService = rideService;
        this.rideGroupService = rideGroupService;
        this.notificationRepository = notificationRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TimetableEntryRecord> listMine(AuthenticatedStudent principal) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        return timetableRepository.findByStudent(student.id());
    }

    @Transactional
    public TimetableEntryRecord addEntry(
        AuthenticatedStudent principal,
        int weekday,
        LocalTime startTime,
        LocalTime endTime,
        String timezone,
        String campusLabel,
        Double campusLat,
        Double campusLng,
        String classLabel
    ) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        if (weekday < 1 || weekday > 7) {
            throw new DomainException("VALIDATION_FAILED", "weekday must be between 1 (Mon) and 7 (Sun)", HttpStatus.BAD_REQUEST);
        }
        if (!endTime.isAfter(startTime)) {
            throw new DomainException("VALIDATION_FAILED", "endTime must be after startTime", HttpStatus.BAD_REQUEST);
        }
        if (campusLat != null && campusLng != null) {
            try {
                new RoutingProvider.GeoPoint(campusLat, campusLng);
            } catch (IllegalArgumentException ex) {
                throw new DomainException("VALIDATION_FAILED", ex.getMessage(), HttpStatus.BAD_REQUEST);
            }
        }
        String tz = (timezone == null || timezone.isBlank()) ? CAMPUS_ZONE.getId() : timezone.trim();
        ZoneId.of(tz);

        return timetableRepository.create(
            student.id(),
            weekday,
            startTime,
            endTime,
            tz,
            campusLabel.trim(),
            campusLat,
            campusLng,
            classLabel != null && !classLabel.isBlank() ? classLabel.trim() : null
        );
    }

    @Transactional
    public void deleteEntry(AuthenticatedStudent principal, UUID entryId) {
        StudentRecord student = studentAccountService.requireActiveStudent(principal);
        int deleted = timetableRepository.deleteOwned(entryId, student.id());
        if (deleted == 0) {
            throw new DomainException("TIMETABLE_ENTRY_NOT_FOUND", "Timetable entry not found", HttpStatus.NOT_FOUND);
        }
    }

    @Transactional(readOnly = true)
    public List<AutopilotSuggestion> suggestAutopilotForDate(
        AuthenticatedStudent principal,
        LocalDate targetDate,
        double originLat,
        double originLng,
        double radiusMeters
    ) {
        var me = studentAccountService.getMe(principal);
        LocalDate effectiveDate = targetDate != null ? targetDate : LocalDate.now(clock.withZone(CAMPUS_ZONE)).plusDays(1);
        int weekday = effectiveDate.getDayOfWeek().getValue();

        List<TimetableEntryRecord> entries = timetableRepository.findByStudentAndWeekday(me.student().id(), weekday);
        List<AutopilotSuggestion> suggestions = new ArrayList<>();

        for (TimetableEntryRecord entry : entries) {
            if (entry.campusLat() == null || entry.campusLng() == null) {
                continue;
            }
            ZoneId zone = ZoneId.of(entry.timezone());
            ZonedDateTime classStart = ZonedDateTime.of(effectiveDate, entry.startTime(), zone);
            Instant windowStart = classStart.minusMinutes(45).toInstant();
            Instant windowEnd = classStart.toInstant();

            List<NearbyOfferCandidate> candidates = rideService.findNearbyOffers(
                principal,
                originLat,
                originLng,
                entry.campusLat(),
                entry.campusLng(),
                windowStart,
                windowEnd,
                radiusMeters,
                1,
                me.profile().preferredWheelerCount()
            );

            suggestions.add(new AutopilotSuggestion(
                entry,
                effectiveDate,
                windowStart,
                windowEnd,
                candidates
            ));
        }
        return suggestions;
    }

    /**
     * Nightly 20:00 IST class-time autopilot reminder notifying students of tomorrow's schedule.
     */
    @Scheduled(cron = "0 0 20 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void runEveningAutopilotNotifications() {
        LocalDate tomorrow = LocalDate.now(clock.withZone(CAMPUS_ZONE)).plusDays(1);
        List<TimetableEntryRecord> entries = timetableRepository.findAllForWeekday(tomorrow.getDayOfWeek().getValue());
        for (TimetableEntryRecord entry : entries) {
            notificationRepository.create(
                entry.studentId(),
                "AUTOPILOT_SUGGESTION",
                objectMapper.writeValueAsString(Map.of(
                    "date", tomorrow.toString(),
                    "campusLabel", entry.campusLabel(),
                    "startTime", entry.startTime().toString(),
                    "classLabel", entry.classLabel() == null ? "Class" : entry.classLabel()
                ))
            );
        }
    }

    /**
     * Missed-class rescue: re-runs matching for updated departure time and requires explicit confirmation
     * before modifying any existing confirmed ride group.
     */
    @Transactional
    public RescueOutcome rescueMissedClass(
        AuthenticatedStudent principal,
        String idempotencyKey,
        RescueCommand cmd
    ) {
        var me = studentAccountService.getMe(principal);
        Integer wheeler = cmd.preferredWheelerCount() != null
            ? cmd.preferredWheelerCount()
            : me.profile().preferredWheelerCount();

        if (cmd.existingGroupId() != null && !cmd.confirmLeaveExistingGroup()) {
            List<NearbyOfferCandidate> preview = rideService.findNearbyOffers(
                principal,
                cmd.originLat(),
                cmd.originLng(),
                cmd.destLat(),
                cmd.destLng(),
                cmd.newWindowStart(),
                cmd.newWindowEnd(),
                cmd.radiusMeters(),
                cmd.seatsNeeded(),
                wheeler
            );
            return new RescueOutcome(true, null, preview);
        }

        if (cmd.existingGroupId() != null && cmd.confirmLeaveExistingGroup()) {
            rideGroupService.cancelParticipation(principal, cmd.existingGroupId(), "rescue-cancel-" + cmd.existingGroupId());
        }

        RideRequestRecord request = rideService.createRequest(
            principal,
            idempotencyKey,
            new RideService.CreateRequestCommand(
                cmd.originLat(),
                cmd.originLng(),
                cmd.destLat(),
                cmd.destLng(),
                cmd.originLabel(),
                cmd.destinationLabel(),
                cmd.newWindowStart(),
                cmd.newWindowEnd(),
                cmd.seatsNeeded(),
                cmd.maxWalkMeters(),
                wheeler
            )
        );

        List<NearbyOfferCandidate> candidates = rideService.findNearbyOffers(
            principal,
            cmd.originLat(),
            cmd.originLng(),
            cmd.destLat(),
            cmd.destLng(),
            cmd.newWindowStart(),
            cmd.newWindowEnd(),
            cmd.radiusMeters(),
            cmd.seatsNeeded(),
            wheeler
        );

        return new RescueOutcome(false, request, candidates);
    }

    /**
     * Timetable entry combined with compatible next-day ride offer candidates.
     */
    public record AutopilotSuggestion(
        TimetableEntryRecord entry,
        LocalDate date,
        Instant suggestedDepartureStart,
        Instant suggestedDepartureEnd,
        List<NearbyOfferCandidate> candidateOffers
    ) {
    }

    /**
     * Missed-class rescue request parameters.
     */
    public record RescueCommand(
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        String originLabel,
        String destinationLabel,
        Instant newWindowStart,
        Instant newWindowEnd,
        int seatsNeeded,
        int maxWalkMeters,
        double radiusMeters,
        Integer preferredWheelerCount,
        UUID existingGroupId,
        boolean confirmLeaveExistingGroup
    ) {
    }

    /**
     * Rescue response requiring explicit confirmation before leaving a confirmed group.
     */
    public record RescueOutcome(
        boolean requiresGroupChangeConfirmation,
        RideRequestRecord newRequest,
        List<NearbyOfferCandidate> candidateOffers
    ) {
    }
}
