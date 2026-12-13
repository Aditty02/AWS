package in.routiq.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import in.routiq.common.DomainException;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.navigation.domain.RoutingProvider;
import in.routiq.modules.navigation.infrastructure.mapbox.MapboxRoutingProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Deterministic contract tests for {@link MapboxRoutingProvider} using sanitized fixtures.
 */
class MapboxRoutingProviderContractTest {

    private MockRestServiceServer mockServer;
    private MapboxRoutingProvider provider;

    @BeforeEach
    void setUp() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("example.edu")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("pk.test-token", "https://api.mapbox.com", 2000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            new RoutiqProperties.Analytics(5, 6.0, 0.065, 150.0, 3),
            RoutiqProperties.Integrations.localDefaults()
        );
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        provider = new MapboxRoutingProvider(props, builder);
    }

    @Test
    void parsesSampleDirectionsFixtureAndConvertsGeoJsonCoordinates() throws Exception {
        Path fixturePath = Path.of("../../tests/fixtures/mapbox-directions-sample.json").toAbsolutePath().normalize();
        String payload = Files.readString(fixturePath);

        mockServer.expect(requestTo(Matchers.containsString("/directions/v5/mapbox/driving/")))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess(payload, MediaType.APPLICATION_JSON));

        RoutingProvider.RouteResult result = provider.getRoute(
            new RoutingProvider.RouteRequest(
                "driving",
                List.of(
                    new RoutingProvider.GeoPoint(20.3555, 85.8189),
                    new RoutingProvider.GeoPoint(20.2682, 85.8435)
                )
            )
        );

        assertThat(result.provider()).isEqualTo("mapbox");
        assertThat(result.distanceMeters()).isEqualTo(11421L);
        assertThat(result.durationSeconds()).isEqualTo(1480L);
        assertThat(result.geometry()).hasSize(3);
        assertThat(result.geometry().getFirst()).isEqualTo(new RoutingProvider.GeoPoint(20.3555, 85.8189));
        assertThat(result.payloadHash()).hasSize(64);
        mockServer.verify();
    }

    @Test
    void mapsNoRouteResponseToRouteUnavailable() {
        mockServer.expect(requestTo(Matchers.containsString("/directions/v5/mapbox/driving/")))
            .andRespond(withSuccess("{\"code\":\"NoRoute\",\"routes\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.getRoute(
            new RoutingProvider.RouteRequest(
                "driving",
                List.of(
                    new RoutingProvider.GeoPoint(20.3555, 85.8189),
                    new RoutingProvider.GeoPoint(20.2682, 85.8435)
                )
            )
        ))
            .isInstanceOf(DomainException.class)
            .extracting("code")
            .isEqualTo("ROUTE_UNAVAILABLE");
    }

    @Test
    void mapsProviderServerErrorToServiceUnavailableWithoutLeakingToken() {
        mockServer.expect(requestTo(Matchers.containsString("/directions-matrix/v1/mapbox/driving/")))
            .andRespond(withServerError());

        assertThatThrownBy(() -> provider.getMatrix(
            new RoutingProvider.MatrixRequest(
                "driving",
                List.of(new RoutingProvider.GeoPoint(20.3555, 85.8189)),
                List.of(new RoutingProvider.GeoPoint(20.2682, 85.8435))
            )
        ))
            .isInstanceOf(DomainException.class)
            .satisfies(ex -> {
                DomainException dex = (DomainException) ex;
                assertThat(dex.getCode()).isEqualTo("ROUTE_UNAVAILABLE");
                assertThat(dex.getMessage()).doesNotContain("pk.test-token");
            });
    }
}
