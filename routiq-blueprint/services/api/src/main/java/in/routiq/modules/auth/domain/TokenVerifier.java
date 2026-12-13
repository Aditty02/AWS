package in.routiq.modules.auth.domain;

import java.util.Optional;

/**
 * Verifies raw bearer identity tokens and checks university eligibility rules.
 */
public interface TokenVerifier {

    Optional<AuthenticatedStudent> verify(String bearerToken);
}
