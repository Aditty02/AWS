package in.routiq.modules.notifications.infrastructure.aws;

import in.routiq.config.RoutiqProperties;
import in.routiq.modules.notifications.domain.SmsProvider;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.lambda.LambdaClient;
import software.amazon.awssdk.services.lambda.model.InvokeRequest;
import software.amazon.awssdk.services.lambda.model.InvokeResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * AWS Lambda implementation of {@link SmsProvider} activated when
 * {@code routiq.integrations.sms.provider=aws-lambda}.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.sms.provider", havingValue = "aws-lambda")
public class AwsLambdaSmsProvider implements SmsProvider {

    private static final Logger LOG = LoggerFactory.getLogger(AwsLambdaSmsProvider.class);

    private final LambdaClient lambdaClient;
    private final String functionName;
    private final ObjectMapper objectMapper;
    private final boolean ownsClient;

    @Autowired
    public AwsLambdaSmsProvider(RoutiqProperties properties, ObjectMapper objectMapper) {
        String configuredRegion = properties.integrations().sms().region();
        Region region = (configuredRegion == null || configuredRegion.isBlank())
            ? Region.AP_SOUTH_1
            : Region.of(configuredRegion.trim());
        this.lambdaClient = LambdaClient.builder()
            .region(region)
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
        this.functionName = properties.integrations().sms().lambdaFunctionName();
        this.objectMapper = objectMapper;
        this.ownsClient = true;
    }

    public AwsLambdaSmsProvider(LambdaClient lambdaClient, String functionName, ObjectMapper objectMapper) {
        this.lambdaClient = lambdaClient;
        this.functionName = functionName;
        this.objectMapper = objectMapper;
        this.ownsClient = false;
    }

    @Override
    public String providerName() {
        return "aws-lambda";
    }

    @Override
    public SmsDispatchResult send(SmsMessage request) {
        try {
            String jsonPayload = objectMapper.writeValueAsString(Map.of(
                "toPhoneE164", request.recipientPhoneE164(),
                "body", request.body(),
                "category", request.category(),
                "correlationId", request.correlationId() == null ? "" : request.correlationId()
            ));
            InvokeResponse response = lambdaClient.invoke(
                InvokeRequest.builder()
                    .functionName(functionName)
                    .payload(SdkBytes.fromUtf8String(jsonPayload))
                    .build()
            );
            if (response.functionError() != null && !response.functionError().isBlank()) {
                return new SmsDispatchResult(providerName(), null, "FAILED", response.functionError());
            }
            String body = response.payload() == null ? "{}" : response.payload().asString(StandardCharsets.UTF_8);
            JsonNode tree = objectMapper.readTree(body);
            String messageId = tree.hasNonNull("messageId") ? tree.get("messageId").asString() : null;
            String status = tree.hasNonNull("status") ? tree.get("status").asString() : "SENT";
            LOG.info("Dispatched AWS Lambda SMS category={} status={}", request.category(), status);
            return new SmsDispatchResult(providerName(), messageId, status, null);
        } catch (SdkException | JacksonException ex) {
            LOG.warn("AWS Lambda SMS dispatch failed category={} error={}", request.category(), ex.getMessage());
            return new SmsDispatchResult(providerName(), null, "FAILED", ex.getMessage());
        }
    }

    @PreDestroy
    public void close() {
        if (ownsClient) {
            lambdaClient.close();
        }
    }
}
