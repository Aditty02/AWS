package in.routiq.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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
    @Valid @NotNull Cors cors,
    @Valid @NotNull(message = "routiq.analytics must be configured: heatmap-min-bucket-count, "
        + "cost-share-per-km-inr, fuel-saved-liters-per-km-assumption, "
        + "route-deviation-corridor-meters and route-deviation-consecutive-samples are required")
    Analytics analytics,
    @Valid @NotNull Integrations integrations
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

    /**
     * Configurable privacy, cost-sharing, emission-factor, and route-deviation thresholds.
     */
    public record Analytics(
        @Min(2) int heatmapMinBucketCount,
        @Positive double costSharePerKmInr,
        @Positive double fuelSavedLitersPerKmAssumption,
        @Positive double routeDeviationCorridorMeters,
        @Min(2) int routeDeviationConsecutiveSamples
    ) {
    }

    /**
     * Pluggable cloud integration providers configured for local or AWS adapters.
     */
    public record Integrations(
        @Valid @NotNull Sms sms,
        @Valid @NotNull Storage storage,
        @Valid @NotNull Cache cache
    ) {
        public static Integrations localDefaults() {
            return new Integrations(
                new Sms("local", "routiq-local-dev-otp-hmac-key", 3, 15, "ap-south-1", "ROUTIQ", ""),
                new Storage("local", "", "ap-south-1", 10),
                new Cache("local", 60, "ap-south-1", "routiq_ephemeral_cache")
            );
        }

        /**
         * SMS trip pass, verification challenge, and safe-arrival escalation settings.
         */
        public record Sms(
            @NotEmpty String provider,
            String otpHmacSecret,
            @Min(1) @Max(20) int maxPassesPerGroup,
            @Min(1) @Max(120) int escalationDelayMinutes,
            String region,
            String snsSenderId,
            String lambdaFunctionName
        ) {
            @AssertTrue(message = "lambdaFunctionName must be set when routiq.integrations.sms.provider=aws-lambda")
            public boolean isLambdaConfigValid() {
                return !"aws-lambda".equalsIgnoreCase(provider)
                    || (lambdaFunctionName != null && !lambdaFunctionName.isBlank());
            }
        }

        /**
         * Signed media object storage settings (local stub or AWS S3).
         */
        public record Storage(
            @NotEmpty String provider,
            String bucketName,
            String region,
            @Min(1) @Max(60) int presignExpiryMinutes
        ) {
            @AssertTrue(message = "bucketName must be set when routiq.integrations.storage.provider=aws-s3")
            public boolean isS3ConfigValid() {
                return !"aws-s3".equalsIgnoreCase(provider) || (bucketName != null && !bucketName.isBlank());
            }
        }

        /**
         * Ephemeral TTL store settings (in-memory local or AWS DynamoDB).
         */
        public record Cache(
            @NotEmpty String provider,
            @Min(5) @Max(3600) int heatmapTtlSeconds,
            String region,
            String dynamoTableName
        ) {
            @AssertTrue(message = "dynamoTableName must be set when routiq.integrations.cache.provider=aws-dynamodb")
            public boolean isDynamoConfigValid() {
                return !"aws-dynamodb".equalsIgnoreCase(provider)
                    || (dynamoTableName != null && !dynamoTableName.isBlank());
            }
        }
    }
}
