package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.common.HealthController;
import in.routiq.common.InMemoryEphemeralCacheStore;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.students.infrastructure.LocalSignedUploadProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class Phase5AdaptersAndSmsTest {

    @Test
    void ephemeralCacheSupportsTtlAndRateCounters() {
        var nowRef = new AtomicReference<>(Instant.parse("2026-12-13T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return nowRef.get();
            }
        };

        var store = new InMemoryEphemeralCacheStore(mutableClock);
        assertThat(store.providerName()).isEqualTo("local");
        store.put("heatmap", "k1", "cached-payload", Duration.ofSeconds(30));
        assertThat(store.get("heatmap", "k1", String.class)).contains("cached-payload");

        nowRef.set(nowRef.get().plusSeconds(31));
        assertThat(store.get("heatmap", "k1", String.class)).isEmpty();

        assertThat(store.incrementCounter("otp", "user-1", Duration.ofMinutes(10))).isEqualTo(1L);
        assertThat(store.incrementCounter("otp", "user-1", Duration.ofMinutes(10))).isEqualTo(2L);
        store.evict("otp", "user-1");
        assertThat(store.incrementCounter("otp", "user-1", Duration.ofMinutes(10))).isEqualTo(1L);
    }

    @Test
    void localSignedUploadAndHealthExposeAwsSwapContracts() {
        var storage = new LocalSignedUploadProvider();
        UUID studentId = UUID.randomUUID();
        var upload = storage.issuePresignedUpload(
            studentId,
            "PROFILE_AVATAR",
            "image/png",
            Instant.parse("2026-12-13T10:10:00Z")
        );
        assertThat(upload.provider()).isEqualTo("local");
        assertThat(upload.uploadMethod()).isEqualTo("PUT");
        assertThat(upload.objectKey()).startsWith("students/" + studentId + "/avatars/").endsWith(".png");
        assertThat(upload.requiredHeaders()).containsEntry("Content-Type", "image/png");

        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("", "https://api.mapbox.com", 4000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            new RoutiqProperties.Analytics(5, 6.0, 0.065, 150.0, 3),
            RoutiqProperties.Integrations.localDefaults()
        );
        var health = new HealthController(Clock.systemUTC(), props).health();
        assertThat(health.config().smsProvider()).isEqualTo("local");
        assertThat(health.config().storageProvider()).isEqualTo("local");
        assertThat(health.config().cacheProvider()).isEqualTo("local");
    }
}
