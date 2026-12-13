package in.routiq.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.routiq.common.aws.AwsDynamoDbCacheStore;
import in.routiq.modules.notifications.domain.SmsProvider;
import in.routiq.modules.notifications.infrastructure.aws.AwsLambdaSmsProvider;
import in.routiq.modules.notifications.infrastructure.aws.AwsSnsSmsProvider;
import in.routiq.modules.students.infrastructure.aws.AwsS3PresignedStorageProvider;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;
import software.amazon.awssdk.services.lambda.LambdaClient;
import software.amazon.awssdk.services.lambda.model.InvokeRequest;
import software.amazon.awssdk.services.lambda.model.InvokeResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sns.model.PublishResponse;
import tools.jackson.databind.ObjectMapper;

class AwsAdaptersUnitTest {

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-13T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void awsSnsProviderPublishesTransactionalSmsAndHandlesSdkFailures() {
        SnsClient snsClient = mock(SnsClient.class);
        when(snsClient.publish(any(PublishRequest.class)))
            .thenReturn(PublishResponse.builder().messageId("sns-msg-123").build());

        var provider = new AwsSnsSmsProvider(snsClient, "ROUTIQ");
        var result = provider.send(new SmsProvider.SmsMessage(
            "+919876543210",
            "Routiq Pass RQ-123456",
            "NO_SMARTPHONE_TRIP_PASS",
            "grp-1"
        ));
        assertThat(result.provider()).isEqualTo("aws-sns");
        assertThat(result.status()).isEqualTo("SENT");
        assertThat(result.providerMessageId()).isEqualTo("sns-msg-123");

        when(snsClient.publish(any(PublishRequest.class)))
            .thenThrow(SdkClientException.create("Simulated network timeout"));
        var failed = provider.send(new SmsProvider.SmsMessage("+919876543210", "Retry", "OTP", "c1"));
        assertThat(failed.status()).isEqualTo("FAILED");
        assertThat(failed.errorMessage()).contains("Simulated network timeout");
    }

    @Test
    void awsLambdaProviderInvokesConfiguredFunctionAndParsesResult() {
        LambdaClient lambdaClient = mock(LambdaClient.class);
        when(lambdaClient.invoke(any(InvokeRequest.class))).thenReturn(
            InvokeResponse.builder()
                .payload(SdkBytes.fromUtf8String("{\"status\":\"SENT\",\"messageId\":\"lam-999\"}"))
                .build()
        );

        var provider = new AwsLambdaSmsProvider(lambdaClient, "routiq-sms-dispatcher", new ObjectMapper());
        var result = provider.send(new SmsProvider.SmsMessage("+919876543210", "Trip alert", "ESCALATION", "g1"));
        assertThat(result.provider()).isEqualTo("aws-lambda");
        assertThat(result.status()).isEqualTo("SENT");
        assertThat(result.providerMessageId()).isEqualTo("lam-999");
    }

    @Test
    void awsS3PresignerBuildsScopedPutUploadContract() throws Exception {
        S3Presigner presigner = mock(S3Presigner.class);
        PresignedPutObjectRequest presignedPut = mock(PresignedPutObjectRequest.class);
        when(presignedPut.url()).thenReturn(URI.create("https://routiq-media.s3.ap-south-1.amazonaws.com/signed").toURL());
        when(presigner.presignPutObject(any(PutObjectPresignRequest.class))).thenReturn(presignedPut);

        var provider = new AwsS3PresignedStorageProvider(presigner, "routiq-media", fixedClock);
        UUID studentId = UUID.randomUUID();
        var result = provider.issuePresignedUpload(
            studentId,
            "VEHICLE_DOC",
            "application/pdf",
            fixedClock.instant().plusSeconds(600)
        );
        assertThat(result.provider()).isEqualTo("aws-s3");
        assertThat(result.uploadMethod()).isEqualTo("PUT");
        assertThat(result.uploadUrl()).startsWith("https://routiq-media.s3.ap-south-1.amazonaws.com/");
        assertThat(result.objectKey()).startsWith("students/" + studentId + "/vehicle-docs/").endsWith(".pdf");
        assertThat(result.requiredHeaders()).containsEntry("Content-Type", "application/pdf");
    }

    @Test
    void awsDynamoDbCacheHandlesPutGetTtlAtomicCounterAndEvict() {
        DynamoDbClient dynamo = mock(DynamoDbClient.class);
        var store = new AwsDynamoDbCacheStore(dynamo, "routiq_ephemeral_cache", new ObjectMapper(), fixedClock);
        assertThat(store.providerName()).isEqualTo("aws-dynamodb");

        store.put("heatmap", "k1", "cached-ok", Duration.ofSeconds(60));
        verify(dynamo).putItem(any(PutItemRequest.class));

        long futureEpoch = fixedClock.instant().plusSeconds(30).getEpochSecond();
        when(dynamo.getItem(any(GetItemRequest.class))).thenReturn(
            GetItemResponse.builder()
                .item(Map.of(
                    "pk", AttributeValue.fromS("heatmap::k1"),
                    "payload_json", AttributeValue.fromS("\"cached-ok\""),
                    "ttl_epoch", AttributeValue.fromN(Long.toString(futureEpoch))
                ))
                .build()
        );
        assertThat(store.get("heatmap", "k1", String.class)).contains("cached-ok");

        when(dynamo.updateItem(any(UpdateItemRequest.class))).thenReturn(
            UpdateItemResponse.builder()
                .attributes(Map.of("hit_count", AttributeValue.fromN("2")))
                .build()
        );
        assertThat(store.incrementCounter("sms-pass", "s1:g1", Duration.ofHours(6))).isEqualTo(2L);

        store.evict("heatmap", "k1");
        verify(dynamo).deleteItem(any(DeleteItemRequest.class));
    }
}
