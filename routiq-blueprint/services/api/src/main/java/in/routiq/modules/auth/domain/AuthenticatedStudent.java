package in.routiq.modules.auth.domain;

import java.util.Set;

/**
 * Verified identity principal resolved strictly from a server-validated ID token.
 */
public record AuthenticatedStudent(
    String firebaseUid,
    String universityEmail,
    Set<String> roles
) {
}
