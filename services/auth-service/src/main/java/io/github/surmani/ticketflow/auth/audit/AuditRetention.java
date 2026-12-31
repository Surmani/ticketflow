package io.github.surmani.ticketflow.auth.audit;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes audit events older than {@code auth.audit.retention}: they include client IPs (personal data), so they are
 * not kept forever. Idempotent, so every instance can run it.
 */
@Component
class AuditRetention {

    private static final Logger LOG = LoggerFactory.getLogger(AuditRetention.class);

    private final AuditEventRepository events;
    private final Clock clock;
    private final Duration retention;

    AuditRetention(AuditEventRepository events, Clock clock, @Value("${auth.audit.retention}") Duration retention) {
        this.events = events;
        this.clock = clock;
        this.retention = retention;
    }

    @Scheduled(cron = "${auth.token-cleanup.cron}", zone = "UTC")
    @Transactional
    public int deleteExpiredEvents() {
        int deleted = events.deleteOlderThan(clock.instant().minus(retention));
        LOG.info("Expired audit events deleted: {}", deleted);
        return deleted;
    }
}
