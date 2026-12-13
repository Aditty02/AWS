package in.routiq.unit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.routiq.common.CorrelationIdFilter;
import in.routiq.common.GlobalExceptionHandler;
import in.routiq.config.ClockConfig;
import in.routiq.config.RoutiqProperties;
import in.routiq.config.SecurityConfig;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.TokenVerifier;
import in.routiq.modules.auth.infrastructure.FirebaseBearerAuthFilter;
import in.routiq.modules.students.api.MeController;
import in.routiq.modules.students.application.StudentAccountService;
import in.routiq.modules.students.domain.StudentProfileRecord;
import in.routiq.modules.students.domain.StudentRecord;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MeController.class)
@Import({
    SecurityConfig.class,
    ClockConfig.class,
    CorrelationIdFilter.class,
    GlobalExceptionHandler.class,
    FirebaseBearerAuthFilter.class
})
@EnableConfigurationProperties(RoutiqProperties.class)
@ActiveProfiles("test")
class MeControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVerifier tokenVerifier;

    @MockitoBean
    private StudentAccountService studentAccountService;

    @Test
    void rejectsUnauthenticatedMeAndProfileUpdates() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
            .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/me/profile")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Aarav\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void returnsStudentProfileWhenBearerTokenVerifies() throws Exception {
        var principal = new AuthenticatedStudent("uid-123", "student@kiit.ac.in", Set.of("STUDENT"));
        when(tokenVerifier.verify("valid-token")).thenReturn(Optional.of(principal));

        var studentId = UUID.randomUUID();
        var now = Instant.parse("2026-12-13T10:00:00Z");
        when(studentAccountService.getMe(any())).thenReturn(
            new StudentAccountService.StudentMeView(
                new StudentRecord(studentId, "uid-123", "student@kiit.ac.in", "STUDENT", "ACTIVE", now, now),
                new StudentProfileRecord("Aarav", null, null, "MIXED", "{}")
            )
        );

        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer valid-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(studentId.toString()))
            .andExpect(jsonPath("$.universityEmail").value("student@kiit.ac.in"))
            .andExpect(jsonPath("$.displayName").value("Aarav"));
    }
}
