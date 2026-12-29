package io.github.surmani.ticketflow.auth.config;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes verification, password reset and refresh tokens some time after they expired, so the tables do not grow
 * forever and token history is not kept longer than needed. An expired token is useless either way.
 *
 * <p>Every instance runs it; the deletes are idempotent, so running twice does no harm.
 */
@Component
class ExpiredTokenCleanup {

    private static final Logger LOG = LoggerFactory.getLogger(ExpiredTokenCleanup.class);
    private static final String[] TABLES = {"email_verification_tokens", "password_reset_tokens", "refresh_tokens"};

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Duration retention;

    ExpiredTokenCleanup(JdbcTemplate jdbc, Clock clock, @Value("${auth.token-cleanup.retention}") Duration retention) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.retention = retention;
    }

    /** Runs on the schedule of {@code auth.token-cleanup.cron}. Returns how many tokens were deleted. */
    @Scheduled(cron = "${auth.token-cleanup.cron}", zone = "UTC")
    @Transactional
    public int deleteExpiredTokens() {
        Timestamp cutoff = Timestamp.from(Instant.now(clock).minus(retention));
        int deleted = 0;
        for (String table : TABLES) {
            // Table names come from the constant above, never from input.
            deleted += jdbc.update("delete from " + table + " where expires_at < ?", cutoff);
        }
        LOG.info("Expired tokens deleted: {}", deleted);
        return deleted;
    }
}
