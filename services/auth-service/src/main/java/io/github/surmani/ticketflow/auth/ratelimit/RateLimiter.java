package io.github.surmani.ticketflow.auth.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.surmani.ticketflow.auth.ratelimit.RateLimitProperties.Limit;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Token-bucket rate limits (Bucket4j) stored in Redis.
 *
 * <p>If Redis cannot be reached, requests are allowed and an error is logged: an outage of the limiter must not take
 * login down. The Argon2id concurrency limit still caps the load, and the actuator health turns DOWN. See
 * {@link RedisCircuitBreaker}.
 */
@Component
public class RateLimiter {

    private static final Logger LOG = LoggerFactory.getLogger(RateLimiter.class);

    private final ProxyManager<String> buckets;
    private final RateLimitProperties properties;
    private final RedisCircuitBreaker circuitBreaker;

    RateLimiter(ProxyManager<String> buckets, RateLimitProperties properties, RedisCircuitBreaker circuitBreaker) {
        this.buckets = buckets;
        this.properties = properties;
        this.circuitBreaker = circuitBreaker;
    }

    /** Counts a login attempt from this IP and for this e-mail. */
    public void checkLogin(String remoteAddress, String email) {
        consume("login-ip", RateLimitKeys.forIp(remoteAddress), properties.loginPerIp());
        consume("login-account", RateLimitKeys.forAccount(email), properties.loginPerAccount());
    }

    /** Counts a registration from this IP. */
    public void checkRegister(String remoteAddress) {
        consume("register-ip", RateLimitKeys.forIp(remoteAddress), properties.registerPerIp());
    }

    /** Counts a verification e-mail resend from this IP and for this e-mail. */
    public void checkResend(String remoteAddress, String email) {
        consume("resend-ip", RateLimitKeys.forIp(remoteAddress), properties.resendPerIp());
        consume("resend-account", RateLimitKeys.forAccount(email), properties.resendPerAccount());
    }

    /** Counts a "forgot password" request from this IP and for this e-mail. */
    public void checkPasswordResetRequest(String remoteAddress, String email) {
        consume("password-reset-ip", RateLimitKeys.forIp(remoteAddress), properties.passwordResetPerIp());
        consume("password-reset-account", RateLimitKeys.forAccount(email), properties.passwordResetPerAccount());
    }

    /** Counts a refresh, logout, e-mail verification or password reset call from this IP. */
    public void checkTokenUse(String remoteAddress) {
        consume("token-ip", RateLimitKeys.forIp(remoteAddress), properties.tokenPerIp());
    }

    private void consume(String name, String key, Limit limit) {
        ConsumptionProbe probe = circuitBreaker.call(
                "rate limiting",
                () -> buckets.builder()
                        .build("auth:rl:" + name + ":" + key, () -> configuration(limit))
                        .tryConsumeAndReturnRemaining(1),
                null);
        if (probe != null && !probe.isConsumed()) {
            LOG.info("Rate limit exceeded: limit={}", name);
            throw new RateLimitExceededException(Duration.ofNanos(probe.getNanosToWaitForRefill()));
        }
    }

    private static BucketConfiguration configuration(Limit limit) {
        return BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(limit.requests())
                        .refillGreedy(limit.requests(), limit.period())
                        .build())
                .build();
    }
}
