package in.routiq.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodically removes expired transient records (location pings, idempotency keys)
 * and expires stale match proposals.
 */
@Component
public class RetentionCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetentionCleanupScheduler.class);

    private final JdbcTemplate jdbcTemplate;

    public RetentionCleanupScheduler(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(fixedDelayString = "PT15M")
    @Transactional
    public void cleanupExpiredTransientData() {
        int deletedPings = jdbcTemplate.update("DELETE FROM location_pings WHERE expires_at < now()");
        int deletedKeys = jdbcTemplate.update("DELETE FROM idempotency_keys WHERE expires_at < now()");
        int expiredProposals = jdbcTemplate.update(
            """
            UPDATE match_proposals
            SET status = 'EXPIRED', updated_at = now()
            WHERE status IN ('PROPOSED', 'ACCEPTED_BY_DRIVER', 'ACCEPTED_BY_RIDERS')
              AND expires_at < now()
            """
        );
        if (deletedPings > 0 || deletedKeys > 0 || expiredProposals > 0) {
            log.info(
                "Cleanup finished: deletedPings={}, deletedIdempotencyKeys={}, expiredProposals={}",
                deletedPings,
                deletedKeys,
                expiredProposals
            );
        }
    }
}
