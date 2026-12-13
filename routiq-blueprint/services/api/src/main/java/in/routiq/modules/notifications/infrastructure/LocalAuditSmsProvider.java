package in.routiq.modules.notifications.infrastructure;

import in.routiq.modules.notifications.domain.SmsProvider;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Local offline SMS adapter that simulates delivery cleanly and masks phone numbers in logs.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.sms.provider", havingValue = "local", matchIfMissing = true)
public class LocalAuditSmsProvider implements SmsProvider {

    private static final Logger LOG = LoggerFactory.getLogger(LocalAuditSmsProvider.class);

    private final AtomicReference<DispatchedSmsSnapshot> lastDispatched = new AtomicReference<>();

    @Override
    public String providerName() {
        return "local";
    }

    @Override
    public SmsDispatchResult send(SmsMessage request) {
        String messageId = "local-sms-" + UUID.randomUUID();
        lastDispatched.set(new DispatchedSmsSnapshot(
            request.recipientPhoneE164(),
            request.body(),
            request.category(),
            messageId
        ));
        LOG.info(
            "Simulated SMS dispatch category={} recipient={} messageId={}",
            request.category(),
            maskPhone(request.recipientPhoneE164()),
            messageId
        );
        return new SmsDispatchResult(providerName(), messageId, "SENT", null);
    }

    /**
     * Test hook for verifying dispatched message content offline without exposing OTPs over HTTP.
     */
    public Optional<DispatchedSmsSnapshot> lastDispatched() {
        return Optional.ofNullable(lastDispatched.get());
    }

    private String maskPhone(String phoneE164) {
        if (phoneE164 == null || phoneE164.length() <= 4) {
            return "****";
        }
        return phoneE164.substring(0, Math.min(3, phoneE164.length()))
            + "****"
            + phoneE164.substring(phoneE164.length() - 4);
    }

    /**
     * Snapshot stored in memory solely for offline integration test verification.
     */
    public record DispatchedSmsSnapshot(
        String recipientPhoneE164,
        String body,
        String category,
        String messageId
    ) {
    }
}
