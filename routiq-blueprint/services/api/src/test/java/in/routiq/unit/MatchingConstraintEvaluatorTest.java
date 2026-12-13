package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.matching.domain.MatchingConstraintEvaluator;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;

class MatchingConstraintEvaluatorTest {

    private final Instant base = Instant.parse("2026-12-13T10:00:00Z");

    @Test
    void acceptsCompatibleCandidateAndProducesExplainableReason() {
        var result = MatchingConstraintEvaluator.evaluate(baseInput("MIXED", "MIXED", 300, 180, false));

        assertThat(result.compatible()).isTrue();
        assertThat(result.score()).isGreaterThan(50.0);
        assertThat(result.reason())
            .contains("pickup is 4 minutes away")
            .contains("departure differs by 5 minutes")
            .contains("estimated detour is 3 minutes");
    }

    @Test
    void rejectsBlockedPairsPreferencesSeatsAndLimits() {
        assertThat(MatchingConstraintEvaluator.evaluate(baseInput("MIXED", "MIXED", 300, 180, true))
            .rejectionReasonCode()).contains("BLOCKED_PAIR");

        assertThat(MatchingConstraintEvaluator.evaluate(baseInput("WOMEN_ONLY", "MIXED", 300, 180, false))
            .rejectionReasonCode()).contains("PREFERENCE_MISMATCH");

        assertThat(MatchingConstraintEvaluator.evaluate(baseInput("WOMEN_ONLY", "WOMEN_ONLY", 300, 180, false))
            .compatible()).isTrue();

        assertThat(MatchingConstraintEvaluator.evaluate(baseInput("MIXED", "MIXED", 800, 180, false))
            .rejectionReasonCode()).contains("WALK_LIMIT_EXCEEDED");

        assertThat(MatchingConstraintEvaluator.evaluate(baseInput("MIXED", "MIXED", 300, 900, false))
            .rejectionReasonCode()).contains("DETOUR_LIMIT_EXCEEDED");

        assertThat(MatchingConstraintEvaluator.evaluate(new MatchingConstraintEvaluator.CandidateInput(
            "driver-1", "rider-1", false, "PUBLISHED", "ACTIVE", 2, 1,
            base, base.plus(20, ChronoUnit.MINUTES), base.plus(5, ChronoUnit.MINUTES), base.plus(25, ChronoUnit.MINUTES),
            "MIXED", "MIXED", 300, 600, 180, 600, 2, 3
        )).rejectionReasonCode()).contains("WHEELER_MISMATCH");

        assertThat(MatchingConstraintEvaluator.evaluate(new MatchingConstraintEvaluator.CandidateInput(
            "driver-1", "rider-1", false, "PUBLISHED", "ACTIVE", 2, 1,
            base, base.plus(20, ChronoUnit.MINUTES), base.plus(5, ChronoUnit.MINUTES), base.plus(25, ChronoUnit.MINUTES),
            "MIXED", "MIXED", 300, 600, 180, 600, 3, 3
        )).compatible()).isTrue();
    }

    private MatchingConstraintEvaluator.CandidateInput baseInput(
        String offerPref,
        String riderPref,
        int walkMeters,
        int detourSeconds,
        boolean blocked
    ) {
        return new MatchingConstraintEvaluator.CandidateInput(
            "driver-1",
            "rider-1",
            blocked,
            "PUBLISHED",
            "ACTIVE",
            2,
            1,
            base,
            base.plus(20, ChronoUnit.MINUTES),
            base.plus(5, ChronoUnit.MINUTES),
            base.plus(25, ChronoUnit.MINUTES),
            offerPref,
            riderPref,
            walkMeters,
            600,
            detourSeconds,
            600
        );
    }
}
