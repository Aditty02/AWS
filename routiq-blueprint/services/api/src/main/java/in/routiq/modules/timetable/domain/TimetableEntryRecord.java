package in.routiq.modules.timetable.domain;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/**
 * User-entered weekly class timetable entry for autopilot and missed-class rescue.
 */
public record TimetableEntryRecord(
    UUID id,
    UUID studentId,
    int weekday,
    LocalTime startTime,
    LocalTime endTime,
    String timezone,
    String campusLabel,
    Double campusLat,
    Double campusLng,
    String classLabel,
    Instant createdAt
) {
}
