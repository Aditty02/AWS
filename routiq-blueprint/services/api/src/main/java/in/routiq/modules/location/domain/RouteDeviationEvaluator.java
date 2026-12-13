package in.routiq.modules.location.domain;

/**
 * Multi-sample route-deviation debounce evaluator.
 * Never triggers an alert on a single noisy or low-accuracy GPS sample.
 */
public final class RouteDeviationEvaluator {

    public static final String NEUTRAL_ALERT_MESSAGE =
        "The current location appears to differ from the planned route. Check the route.";

    private RouteDeviationEvaluator() {
    }

    public static DeviationDecision evaluate(
        boolean highQualitySample,
        Double distanceFromPlannedRouteMeters,
        double corridorMeters,
        int previousConsecutiveCount,
        int requiredConsecutiveSamples,
        boolean alertAlreadyActive
    ) {
        if (!highQualitySample || distanceFromPlannedRouteMeters == null) {
            // Low-quality GPS drift must neither increment the streak nor trigger an alert.
            return new DeviationDecision(previousConsecutiveCount, false, alertAlreadyActive);
        }

        if (distanceFromPlannedRouteMeters <= corridorMeters) {
            return new DeviationDecision(0, false, false);
        }

        int nextStreak = previousConsecutiveCount + 1;
        boolean shouldTriggerNow = !alertAlreadyActive && nextStreak >= requiredConsecutiveSamples;
        boolean nextAlertActive = alertAlreadyActive || shouldTriggerNow;
        return new DeviationDecision(nextStreak, shouldTriggerNow, nextAlertActive);
    }

    /**
     * Route deviation state update after evaluating one ping.
     */
    public record DeviationDecision(
        int nextConsecutiveCount,
        boolean shouldEmitReviewAlert,
        boolean alertActive
    ) {
    }
}
