package in.routiq.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Strongly typed configuration properties validated at startup.
 */
@Validated
@ConfigurationProperties(prefix = "routiq")
public record RoutiqProperties(
    @Valid @NotNull Auth auth,
    @Valid @NotNull Location location,
    @Valid @NotNull Mapbox mapbox,
    @Valid @NotNull Cors cors
) {

    /**
     * Authentication and university eligibility settings.
     */
    public record Auth(
        @Valid @NotNull Firebase firebase,
        @NotEmpty List<String> allowedEmailDomains
    ) {
        @AssertTrue(message = "FIREBASE_PROJECT_ID must be set when Firebase authentication is enabled")
        public boolean isFirebaseConfigValid() {
            return !firebase.enabled() || (firebase.projectId() != null && !firebase.projectId().isBlank());
        }

        /**
         * Firebase Admin SDK verification configuration.
         */
        public record Firebase(
            boolean enabled,
            String projectId,
            String serviceAccountJsonBase64
        ) {
        }
    }

    /**
     * Active-trip location retention settings.
     */
    public record Location(
        @Min(1) @Max(168) int retentionHours
    ) {
    }

    /**
     * Server-side Mapbox routing integration settings.
     */
    public record Mapbox(
        String serverToken,
        @NotEmpty String baseUrl,
        @Min(500) @Max(30000) int timeoutMs
    ) {
    }

    /**
     * Allowed browser origins for CORS and WebSocket handshakes.
     */
    public record Cors(
        @NotEmpty List<String> allowedOrigins
    ) {
    }
}
