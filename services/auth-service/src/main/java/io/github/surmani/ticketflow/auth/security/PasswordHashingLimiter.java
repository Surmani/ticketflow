package io.github.surmani.ticketflow.auth.security;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Caps how many password hashes run at the same time.
 *
 * <p>Argon2id is deliberately expensive (19 MiB of memory per hash), and registration is a public endpoint. Without a
 * cap, a burst of requests could exhaust the service's CPU and memory. When every slot is busy for longer than the wait
 * time, the request is rejected with {@link HashingCapacityExceededException} (HTTP 429). Per-client rate limiting is
 * added by the brute-force protection (#16).
 */
@Component
public class PasswordHashingLimiter {

    private final Semaphore slots;
    private final Duration maxWait;

    public PasswordHashingLimiter(
            @Value("${auth.password-hashing.max-concurrent:#{T(java.lang.Runtime).getRuntime().availableProcessors()}}")
                    int maxConcurrent,
            @Value("${auth.password-hashing.max-wait:2s}") Duration maxWait) {
        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("auth.password-hashing.max-concurrent must be at least 1");
        }
        this.slots = new Semaphore(maxConcurrent, true);
        this.maxWait = maxWait;
    }

    /** Runs a hashing operation once a slot is free, or fails if none frees up within the wait time. */
    public <T> T run(Supplier<T> hashing) {
        boolean acquired;
        try {
            acquired = slots.tryAcquire(maxWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HashingCapacityExceededException();
        }
        if (!acquired) {
            throw new HashingCapacityExceededException();
        }
        try {
            return hashing.get();
        } finally {
            slots.release();
        }
    }

    /** Thrown when the service is too busy hashing passwords to take another request. */
    public static class HashingCapacityExceededException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public HashingCapacityExceededException() {
            super("Too many concurrent password hashing requests");
        }
    }
}
