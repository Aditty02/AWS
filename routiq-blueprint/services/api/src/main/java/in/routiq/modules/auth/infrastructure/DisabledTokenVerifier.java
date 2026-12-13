package in.routiq.modules.auth.infrastructure;

import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.TokenVerifier;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Fail-closed verifier used only when Firebase authentication is explicitly disabled in test/local config.
 */
@Component
@ConditionalOnProperty(prefix = "routiq.auth.firebase", name = "enabled", havingValue = "false")
public class DisabledTokenVerifier implements TokenVerifier {

    @Override
    public Optional<AuthenticatedStudent> verify(String bearerToken) {
        return Optional.empty();
    }
}
