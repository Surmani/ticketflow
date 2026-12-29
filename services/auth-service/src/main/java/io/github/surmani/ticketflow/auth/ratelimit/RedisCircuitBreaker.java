package io.github.surmani.ticketflow.auth.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Skips Redis for a few seconds after it failed, so that during an outage every request does not wait for a timeout.
 * Rate limiting and the lockout are then off (fail open) until Redis answers again.
 */
@Component
class RedisCircuitBreaker {

    private static final Logger LOG = LoggerFactory.getLogger(RedisCircuitBreaker.class);
    static final Duration OPEN_FOR = Duration.ofSeconds(5);

    private final Clock clock;
    private final AtomicReference<Instant> openUntil = new AtomicReference<>(Instant.MIN);

    RedisCircuitBreaker(Clock clock) {
        this.clock = clock;
    }

    /**
     * Runs a Redis call, or returns {@code fallback} without calling Redis while the circuit is open or if the call
     * fails.
     */
    <T> T call(String operation, Supplier<T> redisCall, T fallback) {
        if (clock.instant().isBefore(openUntil.get())) {
            return fallback;
        }
        try {
            return redisCall.get();
        } catch (RuntimeException redisError) {
            openUntil.set(clock.instant().plus(OPEN_FOR));
            LOG.error(
                    "Redis unavailable for {}, brute-force protection skipped for {}s: {}",
                    operation,
                    OPEN_FOR.toSeconds(),
                    redisError.getClass().getSimpleName());
            return fallback;
        }
    }
}
