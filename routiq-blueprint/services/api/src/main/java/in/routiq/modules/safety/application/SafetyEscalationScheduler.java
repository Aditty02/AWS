package in.routiq.modules.safety.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically escalates overdue unconfirmed post-trip safe-arrival check-ins via SMS.
 */
@Component
public class SafetyEscalationScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(SafetyEscalationScheduler.class);

    private final SafetyService safetyService;

    public SafetyEscalationScheduler(SafetyService safetyService) {
        this.safetyService = safetyService;
    }

    @Scheduled(fixedDelayString = "60000")
    public void escalatePendingCheckins() {
        int escalated = safetyService.escalateOverdueCheckins();
        if (escalated > 0) {
            LOG.info("Escalated {} overdue safe-arrival check-ins", escalated);
        }
    }
}
