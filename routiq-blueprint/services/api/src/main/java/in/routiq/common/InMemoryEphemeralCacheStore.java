package in.routiq.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Single-instance in-memory implementation of {@link EphemeralCacheStore}.
 */
@Service
@ConditionalOnProperty(name = "routiq.integrations.cache.provider", havingValue = "local", matchIfMissing = true)
public class InMemoryEphemeralCacheStore implements EphemeralCacheStore {

    private final Clock clock;
    private final ConcurrentMap<String, CacheEntry> entries = new ConcurrentHashMap<>();

    public InMemoryEphemeralCacheStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String providerName() {
        return "local";
    }

    @Override
    public <T> Optional<T> get(String namespace, String key, Class<T> type) {
        String compoundKey = compoundKey(namespace, key);
        CacheEntry entry = entries.get(compoundKey);
        if (entry == null) {
            return Optional.empty();
        }
        Instant now = Instant.now(clock);
        if (!entry.expiresAt().isAfter(now)) {
            entries.remove(compoundKey, entry);
            return Optional.empty();
        }
        if (!type.isInstance(entry.value())) {
            return Optional.empty();
        }
        return Optional.of(type.cast(entry.value()));
    }

    @Override
    public void put(String namespace, String key, Object value, Duration ttl) {
        if (value == null || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        entries.put(compoundKey(namespace, key), new CacheEntry(value, Instant.now(clock).plus(ttl)));
    }

    @Override
    public long incrementCounter(String namespace, String key, Duration window) {
        String compoundKey = compoundKey(namespace, key);
        Instant now = Instant.now(clock);
        CacheEntry updated = entries.compute(compoundKey, (ignored, existing) -> {
            if (existing == null || !existing.expiresAt().isAfter(now) || !(existing.value() instanceof Long)) {
                return new CacheEntry(1L, now.plus(window));
            }
            return new CacheEntry(((Long) existing.value()) + 1L, existing.expiresAt());
        });
        return (Long) updated.value();
    }

    @Override
    public void evict(String namespace, String key) {
        entries.remove(compoundKey(namespace, key));
    }

    private String compoundKey(String namespace, String key) {
        return namespace + "::" + key;
    }

    private record CacheEntry(Object value, Instant expiresAt) {
    }
}
