package in.routiq.modules.timetable.api;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.timetable.application.TimetableService;
import in.routiq.modules.timetable.domain.TimetableEntryRecord;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Class-time autopilot timetable and missed-class rescue endpoints.
 */
@RestController
@RequestMapping("/api/v1/timetable")
public class TimetableController {

    private final TimetableService timetableService;

    public TimetableController(TimetableService timetableService) {
        this.timetableService = timetableService;
    }

    @GetMapping
    public List<TimetableEntryRecord> listMine(@AuthenticationPrincipal AuthenticatedStudent principal) {
        return timetableService.listMine(principal);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TimetableEntryRecord addEntry(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @Valid @RequestBody CreateTimetableEntryRequest request
    ) {
        return timetableService.addEntry(
            principal,
            request.weekday(),
            request.startTime(),
            request.endTime(),
            request.timezone(),
            request.campusLabel(),
            request.campusLat(),
            request.campusLng(),
            request.classLabel()
        );
    }

    @DeleteMapping("/{entryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEntry(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @PathVariable UUID entryId
    ) {
        timetableService.deleteEntry(principal, entryId);
    }

    @GetMapping("/autopilot-suggestions")
    public List<TimetableService.AutopilotSuggestion> autopilotSuggestions(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @RequestParam(required = false) LocalDate date,
        @RequestParam double originLat,
        @RequestParam double originLng,
        @RequestParam(defaultValue = "3000") double radiusMeters
    ) {
        return timetableService.suggestAutopilotForDate(principal, date, originLat, originLng, radiusMeters);
    }

    @PostMapping("/rescue")
    public TimetableService.RescueOutcome rescueMissedClass(
        @AuthenticationPrincipal AuthenticatedStudent principal,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody MissedClassRescueRequest request
    ) {
        return timetableService.rescueMissedClass(
            principal,
            idempotencyKey,
            new TimetableService.RescueCommand(
                request.originLat(),
                request.originLng(),
                request.destLat(),
                request.destLng(),
                request.originLabel(),
                request.destinationLabel(),
                request.newWindowStart(),
                request.newWindowEnd(),
                request.seatsNeeded(),
                request.maxWalkMeters(),
                request.radiusMeters(),
                request.preferredWheelerCount(),
                request.existingGroupId(),
                request.confirmLeaveExistingGroup()
            )
        );
    }

    /**
     * Weekly timetable entry payload.
     */
    public record CreateTimetableEntryRequest(
        @Min(1) @Max(7) int weekday,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @Size(max = 64) String timezone,
        @NotBlank @Size(max = 160) String campusLabel,
        Double campusLat,
        Double campusLng,
        @Size(max = 120) String classLabel
    ) {
    }

    /**
     * Missed-class cancellation or delay re-matching payload.
     */
    public record MissedClassRescueRequest(
        double originLat,
        double originLng,
        double destLat,
        double destLng,
        @NotBlank @Size(max = 200) String originLabel,
        @NotBlank @Size(max = 200) String destinationLabel,
        @NotNull Instant newWindowStart,
        @NotNull Instant newWindowEnd,
        @Min(1) @Max(4) int seatsNeeded,
        @Min(0) @Max(5000) int maxWalkMeters,
        @Min(200) @Max(25000) double radiusMeters,
        @Min(2) @Max(8) Integer preferredWheelerCount,
        UUID existingGroupId,
        boolean confirmLeaveExistingGroup
    ) {
    }
}
