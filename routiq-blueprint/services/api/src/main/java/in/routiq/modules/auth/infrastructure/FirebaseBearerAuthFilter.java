package in.routiq.modules.auth.infrastructure;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.TokenVerifier;
import in.routiq.modules.students.domain.StudentRecord;
import in.routiq.modules.students.infrastructure.StudentRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Extracts Bearer tokens and populates Spring Security context only after server-side verification.
 */
@Component
public class FirebaseBearerAuthFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenVerifier tokenVerifier;
    private final ObjectProvider<StudentRepository> studentRepositoryProvider;

    public FirebaseBearerAuthFilter(
        TokenVerifier tokenVerifier,
        ObjectProvider<StudentRepository> studentRepositoryProvider
    ) {
        this.tokenVerifier = tokenVerifier;
        this.studentRepositoryProvider = studentRepositoryProvider;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            Optional<AuthenticatedStudent> student = tokenVerifier.verify(token);
            if (student.isPresent()) {
                AuthenticatedStudent principal = enrichRoleFromDatabase(student.get());
                List<SimpleGrantedAuthority> authorities = principal.roles().stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
                var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        filterChain.doFilter(request, response);
    }

    private AuthenticatedStudent enrichRoleFromDatabase(AuthenticatedStudent base) {
        StudentRepository repo = studentRepositoryProvider.getIfAvailable();
        if (repo == null) {
            return base;
        }
        Optional<StudentRecord> stored = repo.findByFirebaseUid(base.firebaseUid());
        if (stored.isEmpty()) {
            return base;
        }
        Set<String> roles = new HashSet<>(base.roles());
        roles.add(stored.get().role());
        return new AuthenticatedStudent(base.firebaseUid(), base.universityEmail(), Set.copyOf(roles));
    }
}
