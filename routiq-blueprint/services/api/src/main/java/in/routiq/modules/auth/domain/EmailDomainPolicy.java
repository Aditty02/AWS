package in.routiq.modules.auth.domain;

import java.util.List;
import java.util.Locale;

/**
 * Server-side university email eligibility policy based on configurable allowed domains.
 */
public final class EmailDomainPolicy {

    private EmailDomainPolicy() {
    }

    public static boolean isAllowed(String email, List<String> allowedDomains) {
        if (email == null || email.isBlank() || allowedDomains == null || allowedDomains.isEmpty()) {
            return false;
        }
        int atIndex = email.lastIndexOf('@');
        if (atIndex <= 0 || atIndex == email.length() - 1) {
            return false;
        }
        String domain = email.substring(atIndex + 1).trim().toLowerCase(Locale.ROOT);
        return allowedDomains.stream()
            .filter(d -> d != null && !d.isBlank())
            .map(d -> d.trim().toLowerCase(Locale.ROOT))
            .anyMatch(allowed -> allowed.equals(domain));
    }
}
