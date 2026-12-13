package in.routiq.modules.notifications.application;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publishes WebSocket STOMP group hints strictly AFTER the database transaction commits.
 * REST remains the authoritative source of truth.
 */
@Component
public class GroupEventBroadcaster {

    private final ApplicationEventPublisher eventPublisher;
    private final SimpMessagingTemplate messagingTemplate;
    private final Map<UUID, AtomicLong> sequences = new ConcurrentHashMap<>();

    public GroupEventBroadcaster(ApplicationEventPublisher eventPublisher, SimpMessagingTemplate messagingTemplate) {
        this.eventPublisher = eventPublisher;
        this.messagingTemplate = messagingTemplate;
    }

    public void publishAfterCommit(UUID groupId, String eventType, Map<String, Object> data) {
        long seq = sequences.computeIfAbsent(groupId, ignored -> new AtomicLong(0L)).incrementAndGet();
        eventPublisher.publishEvent(new CommittedGroupEvent(groupId, eventType, seq, Instant.now(), data));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCommittedGroupEvent(CommittedGroupEvent event) {
        messagingTemplate.convertAndSend(
            "/topic/groups/" + event.groupId(),
            new GroupTopicPayload(event.eventType(), event.sequence(), event.groupId(), event.timestamp(), event.data())
        );
    }

    /**
     * Spring application event carrying the committed group hint.
     */
    public record CommittedGroupEvent(
        UUID groupId,
        String eventType,
        long sequence,
        Instant timestamp,
        Map<String, Object> data
    ) {
    }

    /**
     * STOMP payload delivered to authorized subscribers of {@code /topic/groups/{groupId}}.
     */
    public record GroupTopicPayload(
        String type,
        long sequence,
        UUID groupId,
        Instant timestamp,
        Map<String, Object> data
    ) {
    }
}
