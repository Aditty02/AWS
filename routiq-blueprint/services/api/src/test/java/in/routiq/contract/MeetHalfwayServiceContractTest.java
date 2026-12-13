package in.routiq.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import in.routiq.config.RoutiqProperties;
import in.routiq.modules.geofencing.application.MeetHalfwayService;
import in.routiq.modules.geofencing.domain.PickupPointRecord;
import in.routiq.modules.geofencing.infrastructure.PickupPointRepository;
import in.routiq.modules.navigation.infrastructure.mapbox.MapboxRoutingProvider;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Contract test verifying Meet-halfway ranks approved pickup points using walking + driving road costs.
 */
class MeetHalfwayServiceContractTest {

    @Test
    void ranksApprovedPointsByActualWalkingAndDrivingDetour() {
        var props = new RoutiqProperties(
            new RoutiqProperties.Auth(new RoutiqProperties.Auth.Firebase(false, "", ""), List.of("kiit.ac.in")),
            new RoutiqProperties.Location(24),
            new RoutiqProperties.Mapbox("pk.test-token", "https://api.mapbox.com", 2000),
            new RoutiqProperties.Cors(List.of("http://localhost:3000")),
            new RoutiqProperties.Analytics(5, 6.0, 0.065, 150.0, 3),
            RoutiqProperties.Integrations.localDefaults()
        );
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        var routing = new MapboxRoutingProvider(props, builder);

        PickupPointRepository repo = mock(PickupPointRepository.class);
        UUID pt1 = UUID.randomUUID();
        UUID pt2 = UUID.randomUUID();
        when(repo.findNear(20.3555, 85.8189, 2500.0, 10)).thenReturn(List.of(
            new PickupPointRecord(pt1, "Gate A", 20.3560, 85.8195, "VERIFIED", "survey", null, "06:00-22:00", 120.0),
            new PickupPointRecord(pt2, "Gate B", 20.3570, 85.8210, "VERIFIED", "survey", null, "06:00-22:00", 300.0)
        ));

        // 1. Walking matrix (rider -> pt1: 420s, pt2: 180s)
        server.expect(requestTo(Matchers.containsString("/directions-matrix/v1/mapbox/walking/")))
            .andRespond(withSuccess("{\"code\":\"Ok\",\"durations\":[[420,180]],\"distances\":[[520,240]]}", MediaType.APPLICATION_JSON));
        // 2. Direct driver route (600s)
        server.expect(requestTo(Matchers.containsString("/directions/v5/mapbox/driving/")))
            .andRespond(withSuccess("{\"code\":\"Ok\",\"routes\":[{\"distance\":5000,\"duration\":600,\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[85.81,20.35],[85.84,20.26]]}}]}", MediaType.APPLICATION_JSON));
        // 3. Driver origin -> points
        server.expect(requestTo(Matchers.containsString("/directions-matrix/v1/mapbox/driving/")))
            .andRespond(withSuccess("{\"code\":\"Ok\",\"durations\":[[300,250]],\"distances\":[[2000,1800]]}", MediaType.APPLICATION_JSON));
        // 4. Points -> driver destination (2 origins x 1 destination)
        server.expect(requestTo(Matchers.containsString("/directions-matrix/v1/mapbox/driving/")))
            .andRespond(withSuccess("{\"code\":\"Ok\",\"durations\":[[500],[400]],\"distances\":[[4000],[3400]]}", MediaType.APPLICATION_JSON));

        var service = new MeetHalfwayService(repo, routing);
        var ranked = service.suggestMeetHalfway(20.3600, 85.8100, 20.2682, 85.8435, 20.3555, 85.8189, 2500.0);

        assertThat(ranked).hasSize(2);
        // Gate B has shorter walk (180s) + lower driver detour (50s) = 230s vs Gate A (420 + 200 = 620s)
        assertThat(ranked.getFirst().pickupPoint().id()).isEqualTo(pt2);
        assertThat(ranked.getFirst().walkingDurationSeconds()).isEqualTo(180L);
        assertThat(ranked.getFirst().driverDetourSeconds()).isEqualTo(50L);
        server.verify();
    }
}
