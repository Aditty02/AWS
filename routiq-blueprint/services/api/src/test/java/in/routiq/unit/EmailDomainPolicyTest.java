package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.auth.domain.EmailDomainPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmailDomainPolicyTest {

    @Test
    void allowsConfiguredUniversityDomainCaseInsensitively() {
        List<String> allowed = List.of("kiit.ac.in", "example.edu");

        assertThat(EmailDomainPolicy.isAllowed("student@KIIT.AC.IN", allowed)).isTrue();
        assertThat(EmailDomainPolicy.isAllowed("rider@example.edu", allowed)).isTrue();
    }

    @Test
    void rejectsSpoofedSubdomainsAndBlankInputs() {
        List<String> allowed = List.of("kiit.ac.in");

        assertThat(EmailDomainPolicy.isAllowed("student@evil-kiit.ac.in", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("student@sub.kiit.ac.in", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("@kiit.ac.in", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed(null, allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("student@kiit.ac.in", List.of())).isFalse();
    }
}
