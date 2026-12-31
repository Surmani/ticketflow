package io.github.surmani.ticketflow.auth.ratelimit;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Temporary lockout of an e-mail after repeated failed logins.
 *
 * <p>It is keyed by e-mail whether or not an account exists, and answers exactly like a rate limit, so it reveals
 * nothing about which e-mails are registered. While locked, the password is not even checked. Anyone can lock an e-mail
 * by failing on purpose, so the lockout is short and ends by itself; the per-IP limit slows down a single attacker
 * doing so.
 *
 * <p>Like {@link RateLimiter}, it allows the login if Redis cannot be reached (see {@link RedisCircuitBreaker}).
 */
@Component
public class LoginLockout {

    private static final Logger LOG = LoggerFactory.getLogger(LoginLockout.class);

    /**
     * Counts a failure and returns the count. The counter's window starts at the first failure; reaching the maximum
     * replaces the counter with a lock. Atomic, so concurrent failures cannot skip the lock.
     */
    private static final RedisScript<Long> COUNT_FAILURE = RedisScript.of("""
            local failures = redis.call('INCR', KEYS[1])
            if failures == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            if failures >= tonumber(ARGV[2]) then
              redis.call('SET', KEYS[2], '1', 'PX', ARGV[3])
              redis.call('DEL', KEYS[1])
            end
            return failures
            """, Long.class);

    private final StringRedisTemplate redis;
    private final RateLimitProperties.Lockout settings;
    private final RedisCircuitBreaker circuitBreaker;

    LoginLockout(StringRedisTemplate redis, RateLimitProperties properties, RedisCircuitBreaker circuitBreaker) {
        this.redis = redis;
        this.settings = properties.lockout();
        this.circuitBreaker = circuitBreaker;
    }

    /** Refuses the login while the e-mail is locked. */
    public void ensureNotLocked(String email) {
        Long remainingMillis = circuitBreaker.call(
                "login lockout", () -> redis.getExpire(lockKey(email), TimeUnit.MILLISECONDS), null);
        if (remainingMillis != null && remainingMillis > 0) {
            throw new RateLimitExceededException(Duration.ofMillis(remainingMillis));
        }
    }

    /**
     * Records a failed login; locks the e-mail when there were too many. Returns true if this failure started a lock.
     */
    public boolean recordFailure(String email) {
        Long failures = circuitBreaker.call(
                "login lockout",
                () -> redis.execute(
                        COUNT_FAILURE,
                        List.of(failuresKey(email), lockKey(email)),
                        String.valueOf(settings.window().toMillis()),
                        String.valueOf(settings.maxFailures()),
                        String.valueOf(settings.duration().toMillis())),
                null);
        boolean locked = failures != null && failures >= settings.maxFailures();
        if (locked) {
            LOG.warn("Login temporarily locked after {} failed attempts", failures);
        }
        return locked;
    }

    /** Clears the failure count after a correct password. */
    public void recordSuccess(String email) {
        circuitBreaker.call("login lockout", () -> redis.delete(failuresKey(email)), null);
    }

    private static String failuresKey(String email) {
        return "auth:lockout:failures:" + RateLimitKeys.forAccount(email);
    }

    private static String lockKey(String email) {
        return "auth:lockout:locked:" + RateLimitKeys.forAccount(email);
    }
}
