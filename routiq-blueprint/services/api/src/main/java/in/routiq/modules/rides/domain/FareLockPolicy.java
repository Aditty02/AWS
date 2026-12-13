package in.routiq.modules.rides.domain;

/**
 * Deterministic cost-sharing cap and Fare lock calculator.
 * Cost amounts are transparent cost-sharing estimate caps, not commercial taxi fares.
 */
public final class FareLockPolicy {

    public static final String DISCLAIMER =
        "Transparent cost-sharing estimate cap; not a guaranteed commercial fare.";

    private FareLockPolicy() {
    }

    public static FareCapEstimate calculate(
        long routeDistanceMeters,
        int confirmedRiderSeats,
        double costSharePerKmInr
    ) {
        double km = Math.max(0.5, routeDistanceMeters / 1000.0);
        int totalTripEstimateInr = (int) Math.max(20L, Math.round(km * costSharePerKmInr));
        int divisor = Math.max(1, confirmedRiderSeats);
        int maxStudentContributionInr = (int) Math.ceil((double) totalTripEstimateInr / divisor);

        return new FareCapEstimate(
            totalTripEstimateInr,
            maxStudentContributionInr,
            "LOCKED_CAP_HOST_ABSORBS_OR_RECONFIRM",
            true,
            DISCLAIMER
        );
    }

    /**
     * Locked fare cap summary persisted on proposals and ride groups.
     */
    public record FareCapEstimate(
        int totalTripEstimateInr,
        int maxStudentContributionInr,
        String shortfallPolicy,
        boolean reacceptanceRequiredIfCapIncreases,
        String disclaimer
    ) {
    }
}
