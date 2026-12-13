package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;

import in.routiq.modules.auth.domain.EmailDomainPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;

class EmailDomainPolicyTest {

    @Test
    void allowsConfiguredKiitDomainCaseInsensitively() {
        List<String> allowed = List.of("kiit.ac.in");

        assertThat(EmailDomainPolicy.isAllowed("25051606@kiit.ac.in", allowed)).isTrue();
        assertThat(EmailDomainPolicy.isAllowed("25051606@KIIT.AC.IN", allowed)).isTrue();
    }

    @Test
    void rejectsNonKiitSpoofedSubdomainsAndBlankInputs() {
        List<String> allowed = List.of("kiit.ac.in");

        assertThat(EmailDomainPolicy.isAllowed("student@gmail.com", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("student@evil-kiit.ac.in", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("student@sub.kiit.ac.in", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("student@kiit.ac.in.evil.com", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("@kiit.ac.in", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("", allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed(null, allowed)).isFalse();
        assertThat(EmailDomainPolicy.isAllowed("25051606@kiit.ac.in", List.of())).isFalse();
    }
}
