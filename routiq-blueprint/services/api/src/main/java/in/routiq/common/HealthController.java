package in.routiq.common;

import in.routiq.config.RoutiqProperties;
import java.time.Clock;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public liveness endpoint for Phase 0 environment and API wiring checks.
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final Clock clock;
    private final RoutiqProperties properties;

    public HealthController(Clock clock, RoutiqProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        boolean mapboxConfigured = properties.mapbox().serverToken() != null
            && !properties.mapbox().serverToken().isBlank();
        return new HealthResponse(
            "UP",
            "routiq-api",
            Instant.now(clock),
            new ConfigReadiness(
                properties.auth().firebase().enabled(),
                mapboxConfigured,
                properties.location().retentionHours(),
                properties.integrations().sms().provider(),
                properties.integrations().storage().provider(),
                properties.integrations().cache().provider()
            )
        );
    }

    /**
     * Publicly safe service readiness metadata (no secrets or internal host details).
     */
    public record HealthResponse(
        String status,
        String service,
        Instant timestamp,
        ConfigReadiness config
    ) {
    }

    /**
     * Boolean readiness indicators for optional external integrations.
     */
    public record ConfigReadiness(
        boolean firebaseAuthEnabled,
        boolean mapboxServerTokenConfigured,
        int locationRetentionHours,
        String smsProvider,
        String storageProvider,
        String cacheProvider
    ) {
    }
}
