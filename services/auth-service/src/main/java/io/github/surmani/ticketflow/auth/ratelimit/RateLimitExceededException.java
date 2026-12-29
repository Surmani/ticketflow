package io.github.surmani.ticketflow.auth.ratelimit;

import java.time.Duration;

/**
 * Too many requests (HTTP 429). Rate limits and the login lockout use this same exception, so the response does not
 * tell them apart.
 */
public class RateLimitExceededException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient Duration retryAfter;

    public RateLimitExceededException(Duration retryAfter) {
        super("Too many requests");
        this.retryAfter = retryAfter;
    }

    /** Whole seconds until the client may try again, at least 1. */
    public long retryAfterSeconds() {
        long seconds = (retryAfter.toMillis() + 999) / 1000;
        return Math.max(1, seconds);
    }
}
