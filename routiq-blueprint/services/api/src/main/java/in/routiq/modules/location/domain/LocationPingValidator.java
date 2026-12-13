package in.routiq.modules.location.domain;

import in.routiq.modules.navigation.domain.RoutingProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Validates foreground active-trip location pings for freshness, ordering, accuracy, and speed sanity.
 */
public final class LocationPingValidator {

    public static final double MAX_ACCEPTABLE_ACCURACY_METERS = 75.0;
    public static final long MAX_FUTURE_DRIFT_SECONDS = 60L;
    public static final long MAX_STALE_PING_AGE_SECONDS = 300L;
    public static final long LIVE_FRESHNESS_SECONDS = 20L;
    private static final double MAX_PLAUSIBLE_SPEED_MPS = 60.0;

    private LocationPingValidator() {
    }

    public static ValidationResult validate(
        double latitude,
        double longitude,
        float accuracyMeters,
        long sequenceNumber,
        Instant recordedAt,
        Instant serverNow,
        Optional<PreviousPing> previous
    ) {
        try {
            new RoutingProvider.GeoPoint(latitude, longitude);
        } catch (IllegalArgumentException ex) {
            return ValidationResult.rejected("INVALID_COORDINATES", ex.getMessage());
        }
        if (accuracyMeters < 0.0f) {
            return ValidationResult.rejected("INVALID_ACCURACY", "accuracyMeters must be non-negative");
        }
        if (sequenceNumber < 1L) {
            return ValidationResult.rejected("INVALID_SEQUENCE", "sequenceNumber must be >= 1");
        }
        if (recordedAt.isAfter(serverNow.plusSeconds(MAX_FUTURE_DRIFT_SECONDS))) {
            return ValidationResult.rejected("FUTURE_TIMESTAMP", "recordedAt is too far in the future");
        }
        if (recordedAt.isBefore(serverNow.minusSeconds(MAX_STALE_PING_AGE_SECONDS))) {
            return ValidationResult.rejected("STALE_PING", "recordedAt is older than 5 minutes");
        }

        if (previous.isPresent()) {
            PreviousPing prev = previous.get();
            if (sequenceNumber <= prev.sequenceNumber()) {
                return ValidationResult.rejected("DUPLICATE_OR_OUT_OF_ORDER", "sequenceNumber must increase monotonically");
            }
            if (!recordedAt.isAfter(prev.recordedAt())) {
                return ValidationResult.rejected("STALE_TIMESTAMP", "recordedAt must be newer than previous ping");
            }
            long elapsedSeconds = Math.max(1L, Duration.between(prev.recordedAt(), recordedAt).toSeconds());
            if (elapsedSeconds >= 2L) {
                double distanceM = haversineMeters(prev.latitude(), prev.longitude(), latitude, longitude);
                if ((distanceM / elapsedSeconds) > MAX_PLAUSIBLE_SPEED_MPS) {
                    return ValidationResult.rejected("IMPLAUSIBLE_SPEED_JUMP", "Location jump exceeds plausible road speed");
                }
            }
        }

        boolean highQuality = accuracyMeters <= MAX_ACCEPTABLE_ACCURACY_METERS;
        return new ValidationResult(true, null, null, highQuality);
    }

    public static String classifyFreshness(boolean sharingEnabled, Instant lastRecordedAt, Instant now) {
        if (!sharingEnabled) {
            return "SHARING_PAUSED";
        }
        if (lastRecordedAt == null) {
            return "STALE";
        }
        long ageSeconds = Duration.between(lastRecordedAt, now).toSeconds();
        return ageSeconds <= LIVE_FRESHNESS_SECONDS ? "LIVE" : "STALE";
    }

    private static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double earthRadiusM = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return earthRadiusM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /**
     * Previous accepted ping summary used for sequence and speed sanity checks.
     */
    public record PreviousPing(double latitude, double longitude, long sequenceNumber, Instant recordedAt) {
    }

    /**
     * Validation verdict indicating acceptance, error code, and whether accuracy is high enough for route checks.
     */
    public record ValidationResult(boolean accepted, String errorCode, String reason, boolean highQuality) {
        static ValidationResult rejected(String code, String reason) {
            return new ValidationResult(false, code, reason, false);
        }
    }
}
