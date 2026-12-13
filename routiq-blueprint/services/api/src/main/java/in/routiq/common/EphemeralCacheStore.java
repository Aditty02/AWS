package in.routiq.common;

import java.time.Duration;
import java.util.Optional;

/**
 * TTL-scoped ephemeral cache and counter port.
 *
 * <p>Backed locally by an in-memory store; designed for zero-rewrite swapping to
 * Amazon DynamoDB (with TTL) or Amazon ElastiCache after Phase 5.
 */
public interface EphemeralCacheStore {

    String providerName();

    <T> Optional<T> get(String namespace, String key, Class<T> type);

    void put(String namespace, String key, Object value, Duration ttl);

    long incrementCounter(String namespace, String key, Duration window);

    void evict(String namespace, String key);
}
