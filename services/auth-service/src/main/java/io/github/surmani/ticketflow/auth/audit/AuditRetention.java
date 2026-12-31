package io.github.surmani.ticketflow.auth.audit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Deletes audit events older than {@code auth.audit.retention}: they include client IPs (personal data), so they are
 * not kept forever. Deletes in small batches, each in its own short transaction, so a large backlog never holds one
 * long transaction. Idempotent, so every instance can run it.
 */
@Component
class AuditRetention {

    private static final Logger LOG = LoggerFactory.getLogger(AuditRetention.class);

    /** The database refuses to delete younger events (see V7), so the retention cannot be shorter. */
    static final Duration MIN_RETENTION = Duration.ofDays(30);

    static final int BATCH_SIZE = 5_000;

    private final AuditEventRepository events;
    private final Clock clock;
    private final Duration retention;
    private final TransactionTemplate transaction;

    AuditRetention(
            AuditEventRepository events,
            Clock clock,
            @Value("${auth.audit.retention}") Duration retention,
            TransactionTemplate transaction) {
        if (retention.compareTo(MIN_RETENTION) < 0) {
            throw new IllegalStateException("AUTH_AUDIT_RETENTION must be at least 30 days");
        }
        this.events = events;
        this.clock = clock;
        this.retention = retention;
        this.transaction = transaction;
    }

    @Scheduled(cron = "${auth.audit.cleanup-cron}", zone = "UTC")
    public int deleteExpiredEvents() {
        Instant cutoff = clock.instant().minus(retention);
        int total = 0;
        int deleted;
        do {
            deleted = transaction.execute(status -> events.deleteBatchOlderThan(cutoff, BATCH_SIZE));
            total += deleted;
        } while (deleted == BATCH_SIZE);
        LOG.info("Expired audit events deleted: {}", total);
        return total;
    }
}
