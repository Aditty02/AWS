package in.routiq.unit;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.routiq.common.CorrelationIdFilter;
import in.routiq.common.GlobalExceptionHandler;
import in.routiq.config.ClockConfig;
import in.routiq.config.RoutiqProperties;
import in.routiq.config.SecurityConfig;
import in.routiq.modules.admin.api.AdminController;
import in.routiq.modules.admin.application.AdminService;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.TokenVerifier;
import in.routiq.modules.auth.infrastructure.FirebaseBearerAuthFilter;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminController.class)
@Import({
    SecurityConfig.class,
    ClockConfig.class,
    CorrelationIdFilter.class,
    GlobalExceptionHandler.class,
    FirebaseBearerAuthFilter.class
})
@EnableConfigurationProperties(RoutiqProperties.class)
@ActiveProfiles("test")
class AdminAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVerifier tokenVerifier;

    @MockitoBean
    private AdminService adminService;

    @Test
    void rejectsRegularStudentAndAllowsAdmin() throws Exception {
        var studentPrincipal = new AuthenticatedStudent("uid-student", "s@kiit.ac.in", Set.of("STUDENT"));
        var adminPrincipal = new AuthenticatedStudent("uid-admin", "admin@kiit.ac.in", Set.of("STUDENT", "ADMIN"));

        when(tokenVerifier.verify("student-token")).thenReturn(Optional.of(studentPrincipal));
        when(tokenVerifier.verify("admin-token")).thenReturn(Optional.of(adminPrincipal));
        when(adminService.listReports(adminPrincipal)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/admin/reports").header("Authorization", "Bearer student-token"))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/reports").header("Authorization", "Bearer admin-token"))
            .andExpect(status().isOk());
    }
}
