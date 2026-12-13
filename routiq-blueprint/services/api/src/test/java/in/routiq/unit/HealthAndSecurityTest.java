package in.routiq.unit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.routiq.common.CorrelationIdFilter;
import in.routiq.common.GlobalExceptionHandler;
import in.routiq.common.HealthController;
import in.routiq.config.ClockConfig;
import in.routiq.config.RoutiqProperties;
import in.routiq.config.SecurityConfig;
import in.routiq.modules.auth.infrastructure.DisabledTokenVerifier;
import in.routiq.modules.auth.infrastructure.FirebaseBearerAuthFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
@Import({
    SecurityConfig.class,
    ClockConfig.class,
    CorrelationIdFilter.class,
    GlobalExceptionHandler.class,
    FirebaseBearerAuthFilter.class,
    DisabledTokenVerifier.class
})
@EnableConfigurationProperties(RoutiqProperties.class)
@ActiveProfiles("test")
class HealthAndSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReturnsUpWithCorrelationIdAndNoSecrets() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
            .andExpect(status().isOk())
            .andExpect(header().exists("X-Correlation-Id"))
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("routiq-api"))
            .andExpect(jsonPath("$.config.firebaseAuthEnabled").value(false))
            .andExpect(jsonPath("$.config.locationRetentionHours").value(24))
            .andExpect(jsonPath("$.config.smsProvider").value("local"))
            .andExpect(jsonPath("$.config.storageProvider").value("local"))
            .andExpect(jsonPath("$.config.cacheProvider").value("local"));
    }

    @Test
    void unauthenticatedRequestsToProtectedRoutesAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/reports"))
            .andExpect(status().isForbidden());
    }
}
