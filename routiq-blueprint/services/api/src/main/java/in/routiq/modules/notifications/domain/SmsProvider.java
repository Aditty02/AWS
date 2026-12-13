package in.routiq.modules.notifications.domain;

/**
 * Outbound SMS dispatch port for no-smartphone trip passes, contact verification, and safety escalations.
 *
 * <p>Backed locally by {@code LocalAuditSmsProvider}; swap in Amazon SNS or AWS Lambda/SQS
 * by setting {@code routiq.integrations.sms.provider=aws-sns|aws-lambda}.
 */
public interface SmsProvider {

    String providerName();

    SmsDispatchResult send(SmsMessage request);

    /**
     * Normalized SMS dispatch command.
     */
    record SmsMessage(
        String recipientPhoneE164,
        String body,
        String category,
        String correlationId
    ) {
    }

    /**
     * Normalized SMS delivery outcome.
     */
    record SmsDispatchResult(
        String provider,
        String providerMessageId,
        String status,
        String errorMessage
    ) {
    }
}
