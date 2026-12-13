package in.routiq.modules.matching.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Deterministic, testable rule engine for ride-matching constraints and explainable ranking.
 * Never delegates eligibility or safety decisions to an LLM.
 */
public final class MatchingConstraintEvaluator {

    private MatchingConstraintEvaluator() {
    }

    public static EvaluationResult evaluate(CandidateInput input) {
        if (input.driverStudentId().equals(input.riderStudentId())) {
            return EvaluationResult.rejected("SELF_MATCH");
        }
        if (input.blockedPair()) {
            return EvaluationResult.rejected("BLOCKED_PAIR");
        }
        if (!"PUBLISHED".equals(input.offerStatus()) && !"MATCHING".equals(input.offerStatus())
            && !"CONFIRMED".equals(input.offerStatus())) {
            return EvaluationResult.rejected("OFFER_NOT_ACTIVE");
        }
        if (!"ACTIVE".equals(input.requestStatus())) {
            return EvaluationResult.rejected("REQUEST_NOT_ACTIVE");
        }
        if (input.seatsAvailable() < input.seatsNeeded()) {
            return EvaluationResult.rejected("SEAT_CAPACITY_REACHED");
        }
        if (input.preferredWheelerCount() != null && input.offerWheelerCount() != input.preferredWheelerCount()) {
            return EvaluationResult.rejected("WHEELER_MISMATCH");
        }
        boolean overlaps = !input.offerEnd().isBefore(input.requestStart())
            && !input.requestEnd().isBefore(input.offerStart());
        if (!overlaps) {
            return EvaluationResult.rejected("TIME_WINDOW_MISMATCH");
        }
        if (!isGroupPreferenceCompatible(input.offerGroupPreference(), input.riderGroupPreference())) {
            return EvaluationResult.rejected("PREFERENCE_MISMATCH");
        }
        if (input.walkMeters() > input.maxWalkMeters()) {
            return EvaluationResult.rejected("WALK_LIMIT_EXCEEDED");
        }
        if (input.detourSeconds() > input.maxDetourSeconds()) {
            return EvaluationResult.rejected("DETOUR_LIMIT_EXCEEDED");
        }

        long departureDiffMinutes = Math.abs(
            Duration.between(input.offerStart(), input.requestStart()).toMinutes()
        );
        int pickupMinutes = (int) Math.max(1L, Math.round(input.walkMeters() / 75.0));
        int detourMinutes = (int) Math.max(0L, Math.round(input.detourSeconds() / 60.0));

        double rawScore = 100.0
            - (detourMinutes * 2.5)
            - (pickupMinutes * 1.5)
            - (departureDiffMinutes * 0.75);
        double clampedScore = Math.max(1.0, Math.min(100.0, rawScore));

        String reason = String.format(
            "Matched (%d-wheeler) because pickup is %d minutes away, departure differs by %d minutes, and estimated detour is %d minutes.",
            input.offerWheelerCount(),
            pickupMinutes,
            departureDiffMinutes,
            detourMinutes
        );

        return new EvaluationResult(
            true,
            null,
            clampedScore,
            pickupMinutes,
            departureDiffMinutes,
            detourMinutes,
            reason
        );
    }

    public static boolean isGroupPreferenceCompatible(String offerPref, String riderPref) {
        String o = normalizePref(offerPref);
        String r = normalizePref(riderPref);
        if ("MIXED".equals(o) && "MIXED".equals(r)) {
            return true;
        }
        return o.equals(r);
    }

    private static String normalizePref(String pref) {
        return (pref == null || pref.isBlank()) ? "MIXED" : pref.trim().toUpperCase();
    }

    /**
     * All deterministic constraint inputs for one offer-request pair.
     */
    public record CandidateInput(
        String driverStudentId,
        String riderStudentId,
        boolean blockedPair,
        String offerStatus,
        String requestStatus,
        int seatsAvailable,
        int seatsNeeded,
        Instant offerStart,
        Instant offerEnd,
        Instant requestStart,
        Instant requestEnd,
        String offerGroupPreference,
        String riderGroupPreference,
        int walkMeters,
        int maxWalkMeters,
        int detourSeconds,
        int maxDetourSeconds,
        int offerWheelerCount,
        Integer preferredWheelerCount
    ) {
        public CandidateInput(
            String driverStudentId,
            String riderStudentId,
            boolean blockedPair,
            String offerStatus,
            String requestStatus,
            int seatsAvailable,
            int seatsNeeded,
            Instant offerStart,
            Instant offerEnd,
            Instant requestStart,
            Instant requestEnd,
            String offerGroupPreference,
            String riderGroupPreference,
            int walkMeters,
            int maxWalkMeters,
            int detourSeconds,
            int maxDetourSeconds
        ) {
            this(
                driverStudentId, riderStudentId, blockedPair, offerStatus, requestStatus,
                seatsAvailable, seatsNeeded, offerStart, offerEnd, requestStart, requestEnd,
                offerGroupPreference, riderGroupPreference, walkMeters, maxWalkMeters,
                detourSeconds, maxDetourSeconds, 4, null
            );
        }
    }

    /**
     * Deterministic evaluation output with rejection code or explainable match score.
     */
    public record EvaluationResult(
        boolean compatible,
        String rejectionCode,
        double score,
        int pickupMinutes,
        long departureDiffMinutes,
        int detourMinutes,
        String reason
    ) {
        static EvaluationResult rejected(String code) {
            return new EvaluationResult(false, code, 0.0, 0, 0L, 0, "");
        }

        public Optional<String> rejectionReasonCode() {
            return Optional.ofNullable(rejectionCode);
        }
    }
}
