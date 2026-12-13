package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.location.domain.LocationPingValidator;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LocationPingValidatorTest {

    private final Instant now = Instant.parse("2026-12-13T12:00:00Z");

    @Test
    void acceptsValidFreshPingAndFlagsLowAccuracy() {
        var good = LocationPingValidator.validate(20.3555, 85.8189, 12.0f, 1L, now.minusSeconds(3), now, Optional.empty());
        assertThat(good.accepted()).isTrue();
        assertThat(good.highQuality()).isTrue();

        var noisy = LocationPingValidator.validate(20.3555, 85.8189, 120.0f, 1L, now.minusSeconds(3), now, Optional.empty());
        assertThat(noisy.accepted()).isTrue();
        assertThat(noisy.highQuality()).isFalse();
    }

    @Test
    void rejectsDuplicateSequenceStaleTimestampAndImplausibleSpeedJump() {
        var prev = Optional.of(new LocationPingValidator.PreviousPing(20.3555, 85.8189, 5L, now.minusSeconds(10)));

        assertThat(LocationPingValidator.validate(20.3556, 85.8190, 10.0f, 5L, now.minusSeconds(2), now, prev)
            .errorCode()).isEqualTo("DUPLICATE_OR_OUT_OF_ORDER");

        assertThat(LocationPingValidator.validate(20.3556, 85.8190, 10.0f, 6L, now.minusSeconds(400), now, Optional.empty())
            .errorCode()).isEqualTo("STALE_PING");

        // Jump ~11km in 5 seconds (> 2000 m/s) must be rejected.
        assertThat(LocationPingValidator.validate(20.4555, 85.8189, 10.0f, 6L, now.minusSeconds(5), now, prev)
            .errorCode()).isEqualTo("IMPLAUSIBLE_SPEED_JUMP");
    }

    @Test
    void classifiesFreshnessStatesHonestly() {
        assertThat(LocationPingValidator.classifyFreshness(false, now, now)).isEqualTo("SHARING_PAUSED");
        assertThat(LocationPingValidator.classifyFreshness(true, now.minusSeconds(5), now)).isEqualTo("LIVE");
        assertThat(LocationPingValidator.classifyFreshness(true, now.minusSeconds(35), now)).isEqualTo("STALE");
    }
}
