package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.config.RoutiqProperties;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoutiqPropertiesValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void rejectsEnabledFirebaseWithoutProjectId() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(true, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("", "https://api.mapbox.com", 4000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            new RoutiqProperties.Analytics(5, 6.0, 0.065, 150.0, 3),
            RoutiqProperties.Integrations.localDefaults()
        );

        assertThat(validator.validate(props)).isNotEmpty();
    }

    @Test
    void rejectsMissingAnalyticsWithExplicitMessage() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("", "https://api.mapbox.com", 4000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            null,
            RoutiqProperties.Integrations.localDefaults()
        );

        assertThat(validator.validate(props))
            .extracting(violation -> violation.getMessage())
            .anyMatch(message -> message.startsWith("routiq.analytics must be configured"));
    }

    @Test
    void acceptsValidTestConfiguration() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("", "https://api.mapbox.com", 4000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            new RoutiqProperties.Analytics(5, 6.0, 0.065, 150.0, 3),
            RoutiqProperties.Integrations.localDefaults()
        );

        assertThat(validator.validate(props)).isEmpty();
    }

    @Test
    void rejectsAwsProvidersMissingRequiredTargetNames() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("", "https://api.mapbox.com", 4000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            new RoutiqProperties.Analytics(5, 6.0, 0.065, 150.0, 3),
            new RoutiqProperties.Integrations(
                new RoutiqProperties.Integrations.Sms("aws-lambda", "secret", 3, 15, "ap-south-1", "ROUTIQ", ""),
                new RoutiqProperties.Integrations.Storage("aws-s3", "", "ap-south-1", 10),
                new RoutiqProperties.Integrations.Cache("aws-dynamodb", 60, "ap-south-1", "")
            )
        );

        assertThat(validator.validate(props)).hasSize(3);
    }
}
