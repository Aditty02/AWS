package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.analytics.domain.GreenScoreCalculator;
import in.routiq.modules.location.domain.RouteDeviationEvaluator;
import in.routiq.modules.rides.domain.FareLockPolicy;
import org.junit.jupiter.api.Test;

class Phase4CalculatorsTest {

    @Test
    void routeDeviationRequiresThreeConsecutiveHighQualityOffRouteSamples() {
        var lowAccuracy = RouteDeviationEvaluator.evaluate(false, 400.0, 150.0, 0, 3, false);
        assertThat(lowAccuracy.nextConsecutiveCount()).isZero();
        assertThat(lowAccuracy.shouldEmitReviewAlert()).isFalse();

        var s1 = RouteDeviationEvaluator.evaluate(true, 220.0, 150.0, 0, 3, false);
        assertThat(s1.nextConsecutiveCount()).isEqualTo(1);
        assertThat(s1.shouldEmitReviewAlert()).isFalse();

        var s2 = RouteDeviationEvaluator.evaluate(true, 230.0, 150.0, s1.nextConsecutiveCount(), 3, s1.alertActive());
        assertThat(s2.nextConsecutiveCount()).isEqualTo(2);
        assertThat(s2.shouldEmitReviewAlert()).isFalse();

        var s3 = RouteDeviationEvaluator.evaluate(true, 250.0, 150.0, s2.nextConsecutiveCount(), 3, s2.alertActive());
        assertThat(s3.nextConsecutiveCount()).isEqualTo(3);
        assertThat(s3.shouldEmitReviewAlert()).isTrue();
        assertThat(s3.alertActive()).isTrue();

        // Back on corridor resets streak.
        var recovered = RouteDeviationEvaluator.evaluate(true, 40.0, 150.0, 3, 3, true);
        assertThat(recovered.nextConsecutiveCount()).isZero();
        assertThat(recovered.alertActive()).isFalse();
    }

    @Test
    void fareLockAndGreenScoreUseExplicitPoliciesAndEstimates() {
        var cap = FareLockPolicy.calculate(10000L, 2, 6.0);
        assertThat(cap.totalTripEstimateInr()).isEqualTo(60);
        assertThat(cap.maxStudentContributionInr()).isEqualTo(30);
        assertThat(cap.reacceptanceRequiredIfCapIncreases()).isTrue();

        var green = GreenScoreCalculator.calculate(12000L, 2, 0.065);
        assertThat(green.isEstimate()).isTrue();
        assertThat(green.sharedKilometersEstimate()).isEqualTo(12.0);
        assertThat(green.estimatedFuelSavedLiters()).isEqualTo(0.78);
    }
}
