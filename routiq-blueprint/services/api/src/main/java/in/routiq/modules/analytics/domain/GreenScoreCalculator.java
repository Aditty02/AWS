package in.routiq.modules.analytics.domain;

/**
 * Deterministic Green score estimator using documented assumptions.
 * Always labeled as an estimate rather than measured carbon savings.
 */
public final class GreenScoreCalculator {

    public static final String METHODOLOGY_NOTE =
        "Estimated avoided solo travel using route snapshot distances and configured fuel consumption factor; not measured tailpipe savings.";

    private GreenScoreCalculator() {
    }

    public static GreenScoreEstimate calculate(
        long sharedDistanceMeters,
        int completedSharedTrips,
        double fuelSavedLitersPerKmAssumption
    ) {
        double sharedKm = Math.max(0.0, sharedDistanceMeters / 1000.0);
        double estimatedFuelSavedLiters = Math.round(sharedKm * fuelSavedLitersPerKmAssumption * 100.0) / 100.0;
        double roundedKm = Math.round(sharedKm * 10.0) / 10.0;

        return new GreenScoreEstimate(
            completedSharedTrips,
            roundedKm,
            estimatedFuelSavedLiters,
            true,
            METHODOLOGY_NOTE
        );
    }

    /**
     * Estimated shared kilometres and fuel savings summary.
     */
    public record GreenScoreEstimate(
        int completedSharedTrips,
        double sharedKilometersEstimate,
        double estimatedFuelSavedLiters,
        boolean isEstimate,
        String methodologyNote
    ) {
    }
}
