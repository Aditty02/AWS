package in.routiq.common.aws;

import in.routiq.common.EphemeralCacheStore;
import in.routiq.config.RoutiqProperties;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Amazon DynamoDB TTL implementation of {@link EphemeralCacheStore} activated when
 * {@code routiq.integrations.cache.provider=aws-dynamodb}.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.cache.provider", havingValue = "aws-dynamodb")
public class AwsDynamoDbCacheStore implements EphemeralCacheStore {

    private static final Logger LOG = LoggerFactory.getLogger(AwsDynamoDbCacheStore.class);

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final boolean ownsClient;

    @Autowired
    public AwsDynamoDbCacheStore(RoutiqProperties properties, ObjectMapper objectMapper, Clock clock) {
        String configuredRegion = properties.integrations().cache().region();
        Region region = (configuredRegion == null || configuredRegion.isBlank())
            ? Region.AP_SOUTH_1
            : Region.of(configuredRegion.trim());
        this.dynamoDbClient = DynamoDbClient.builder()
            .region(region)
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
        this.tableName = properties.integrations().cache().dynamoTableName();
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.ownsClient = true;
    }

    public AwsDynamoDbCacheStore(
        DynamoDbClient dynamoDbClient,
        String tableName,
        ObjectMapper objectMapper,
        Clock clock
    ) {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = tableName;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.ownsClient = false;
    }

    @Override
    public String providerName() {
        return "aws-dynamodb";
    }

    @Override
    public <T> Optional<T> get(String namespace, String key, Class<T> type) {
        try {
            GetItemResponse response = dynamoDbClient.getItem(
                GetItemRequest.builder()
                    .tableName(tableName)
                    .key(Map.of("pk", AttributeValue.fromS(compoundKey(namespace, key))))
                    .build()
            );
            if (!response.hasItem()) {
                return Optional.empty();
            }
            Map<String, AttributeValue> item = response.item();
            AttributeValue ttlAttr = item.get("ttl_epoch");
            long nowEpoch = Instant.now(clock).getEpochSecond();
            if (ttlAttr != null && ttlAttr.n() != null && Long.parseLong(ttlAttr.n()) <= nowEpoch) {
                return Optional.empty();
            }
            AttributeValue payloadAttr = item.get("payload_json");
            if (payloadAttr == null || payloadAttr.s() == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(payloadAttr.s(), type));
        } catch (SdkException | JacksonException | NumberFormatException ex) {
            LOG.warn("DynamoDB cache get fallback for key={}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void put(String namespace, String key, Object value, Duration ttl) {
        if (value == null || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            long ttlEpoch = Instant.now(clock).plus(ttl).getEpochSecond();
            String json = objectMapper.writeValueAsString(value);
            dynamoDbClient.putItem(
                PutItemRequest.builder()
                    .tableName(tableName)
                    .item(Map.of(
                        "pk", AttributeValue.fromS(compoundKey(namespace, key)),
                        "payload_json", AttributeValue.fromS(json),
                        "ttl_epoch", AttributeValue.fromN(Long.toString(ttlEpoch))
                    ))
                    .build()
            );
        } catch (SdkException | JacksonException ex) {
            LOG.warn("DynamoDB cache put skipped for key={}: {}", key, ex.getMessage());
        }
    }

    @Override
    public long incrementCounter(String namespace, String key, Duration window) {
        long ttlEpoch = Instant.now(clock).plus(window).getEpochSecond();
        String pk = compoundKey(namespace, key);
        try {
            UpdateItemResponse response = dynamoDbClient.updateItem(
                UpdateItemRequest.builder()
                    .tableName(tableName)
                    .key(Map.of("pk", AttributeValue.fromS(pk)))
                    .updateExpression("ADD hit_count :inc SET ttl_epoch = if_not_exists(ttl_epoch, :ttl)")
                    .expressionAttributeValues(Map.of(
                        ":inc", AttributeValue.fromN("1"),
                        ":ttl", AttributeValue.fromN(Long.toString(ttlEpoch))
                    ))
                    .returnValues(ReturnValue.UPDATED_NEW)
                    .build()
            );
            AttributeValue countAttr = response.attributes().get("hit_count");
            return countAttr != null && countAttr.n() != null ? Long.parseLong(countAttr.n()) : 1L;
        } catch (SdkException | NumberFormatException ex) {
            LOG.warn("DynamoDB counter increment failed for key={}: {}", key, ex.getMessage());
            return 1L;
        }
    }

    @Override
    public void evict(String namespace, String key) {
        try {
            dynamoDbClient.deleteItem(
                DeleteItemRequest.builder()
                    .tableName(tableName)
                    .key(Map.of("pk", AttributeValue.fromS(compoundKey(namespace, key))))
                    .build()
            );
        } catch (SdkException ex) {
            LOG.warn("DynamoDB evict failed for key={}: {}", key, ex.getMessage());
        }
    }

    private String compoundKey(String namespace, String key) {
        return namespace + "::" + key;
    }

    @PreDestroy
    public void close() {
        if (ownsClient) {
            dynamoDbClient.close();
        }
    }
}
