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
            new RoutiqProperties.Cors(List.of("http://localhost:3000"))
        );

        assertThat(validator.validate(props)).isNotEmpty();
    }

    @Test
    void acceptsValidTestConfiguration() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("", "https://api.mapbox.com", 4000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000"))
        );

        assertThat(validator.validate(props)).isEmpty();
    }
}
