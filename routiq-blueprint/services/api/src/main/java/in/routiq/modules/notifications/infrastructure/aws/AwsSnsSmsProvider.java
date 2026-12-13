package in.routiq.modules.notifications.infrastructure.aws;

import in.routiq.config.RoutiqProperties;
import in.routiq.modules.notifications.domain.SmsProvider;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.PublishResponse;

/**
 * Amazon SNS implementation of {@link SmsProvider} activated when
 * {@code routiq.integrations.sms.provider=aws-sns}.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.sms.provider", havingValue = "aws-sns")
public class AwsSnsSmsProvider implements SmsProvider {

    private static final Logger LOG = LoggerFactory.getLogger(AwsSnsSmsProvider.class);

    private final SnsClient snsClient;
    private final String senderId;
    private final boolean ownsClient;

    @Autowired
    public AwsSnsSmsProvider(RoutiqProperties properties) {
        String configuredRegion = properties.integrations().sms().region();
        Region region = (configuredRegion == null || configuredRegion.isBlank())
            ? Region.AP_SOUTH_1
            : Region.of(configuredRegion.trim());
        this.snsClient = SnsClient.builder()
            .region(region)
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
        this.senderId = properties.integrations().sms().snsSenderId();
        this.ownsClient = true;
    }

    public AwsSnsSmsProvider(SnsClient snsClient, String senderId) {
        this.snsClient = snsClient;
        this.senderId = senderId;
        this.ownsClient = false;
    }

    @Override
    public String providerName() {
        return "aws-sns";
    }

    @Override
    public SmsDispatchResult send(SmsMessage request) {
        Map<String, MessageAttributeValue> attributes = new HashMap<>();
        attributes.put(
            "AWS.SNS.SMS.SMSType",
            MessageAttributeValue.builder().dataType("String").stringValue("Transactional").build()
        );
        if (senderId != null && !senderId.isBlank()) {
            attributes.put(
                "AWS.SNS.SMS.SenderID",
                MessageAttributeValue.builder().dataType("String").stringValue(senderId.trim()).build()
            );
        }

        try {
            PublishResponse response = snsClient.publish(
                PublishRequest.builder()
                    .phoneNumber(request.recipientPhoneE164())
                    .message(request.body())
                    .messageAttributes(attributes)
                    .build()
            );
            LOG.info("Dispatched AWS SNS SMS category={} messageId={}", request.category(), response.messageId());
            return new SmsDispatchResult(providerName(), response.messageId(), "SENT", null);
        } catch (SdkException ex) {
            LOG.warn("AWS SNS SMS dispatch failed category={} error={}", request.category(), ex.getMessage());
            return new SmsDispatchResult(providerName(), null, "FAILED", ex.getMessage());
        }
    }

    @PreDestroy
    public void close() {
        if (ownsClient) {
            snsClient.close();
        }
    }
}
