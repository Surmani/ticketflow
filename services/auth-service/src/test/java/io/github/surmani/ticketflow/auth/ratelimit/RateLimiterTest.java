package io.github.surmani.ticketflow.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.surmani.ticketflow.auth.ratelimit.RateLimitProperties.Limit;
import io.github.surmani.ticketflow.auth.ratelimit.RateLimitProperties.Lockout;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RateLimiterTest {

    private static final Limit ONE_PER_MINUTE = new Limit(1, Duration.ofMinutes(1));
    private static final RateLimitProperties PROPERTIES = new RateLimitProperties(
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            ONE_PER_MINUTE,
            new Lockout(1, Duration.ofMinutes(1), Duration.ofMinutes(1)));

    @Test
    @SuppressWarnings("unchecked")
    void redisOutageAllowsTheRequest() {
        ProxyManager<String> broken = mock(ProxyManager.class);
        when(broken.builder()).thenThrow(new IllegalStateException("connection refused"));

        RateLimiter limiter = new RateLimiter(broken, PROPERTIES, new RedisCircuitBreaker(Clock.systemUTC()));

        assertThatCode(() -> limiter.checkLogin("203.0.113.7", "lucas@example.com"))
                .doesNotThrowAnyException();
    }

    @Test
    void redisOutageDoesNotBreakTheLockout() {
        StringRedisTemplate broken = mock(StringRedisTemplate.class);
        when(broken.getExpire(any(), any())).thenThrow(new RedisConnectionFailureException("down"));
        when(broken.execute(any(RedisScript.class), any(List.class), any(Object[].class)))
                .thenThrow(new RedisConnectionFailureException("down"));
        when(broken.delete(any(String.class))).thenThrow(new RedisConnectionFailureException("down"));

        LoginLockout lockout = new LoginLockout(broken, PROPERTIES, new RedisCircuitBreaker(Clock.systemUTC()));

        assertThatCode(() -> {
                    lockout.ensureNotLocked("lucas@example.com");
                    lockout.recordFailure("lucas@example.com");
                    lockout.recordSuccess("lucas@example.com");
                })
                .doesNotThrowAnyException();
    }

    @Test
    @SuppressWarnings("unchecked")
    void afterAFailureRedisIsSkippedForAFewSecondsThenTriedAgain() {
        MutableClock clock = new MutableClock();
        RedisCircuitBreaker breaker = new RedisCircuitBreaker(clock);
        AtomicInteger calls = new AtomicInteger();
        Supplier<String> failing = () -> {
            calls.incrementAndGet();
            throw new RedisConnectionFailureException("down");
        };

        assertThat(breaker.call("test", failing, "fallback")).isEqualTo("fallback");
        breaker.call("test", failing, "fallback");
        assertThat(calls).as("skipped while open").hasValue(1);

        clock.advance(RedisCircuitBreaker.OPEN_FOR);
        assertThat(breaker.call("test", () -> "ok", "fallback")).isEqualTo("ok");
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void retryAfterIsRoundedUpToWholeSeconds() {
        assertThat(new RateLimitExceededException(Duration.ofMillis(1500)).retryAfterSeconds())
                .isEqualTo(2);
        assertThat(new RateLimitExceededException(Duration.ZERO).retryAfterSeconds())
                .isEqualTo(1);
    }
}
