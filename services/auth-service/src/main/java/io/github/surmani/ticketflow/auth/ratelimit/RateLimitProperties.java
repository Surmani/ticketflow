package io.github.surmani.ticketflow.auth.ratelimit;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits under {@code auth.rate-limit}.
 *
 * @param loginPerIp login attempts from one client IP
 * @param loginPerAccount login attempts for one e-mail, from any IP
 * @param registerPerIp registrations from one client IP
 * @param resendPerIp verification e-mail resends from one client IP
 * @param resendPerAccount verification e-mail resends for one e-mail
 * @param passwordResetPerIp "forgot password" requests from one client IP
 * @param passwordResetPerAccount "forgot password" requests for one e-mail
 * @param tokenPerIp refresh, logout and e-mail verification calls from one client IP
 * @param lockout temporary lockout after repeated failed logins
 */
@ConfigurationProperties("auth.rate-limit")
public record RateLimitProperties(
        Limit loginPerIp,
        Limit loginPerAccount,
        Limit registerPerIp,
        Limit resendPerIp,
        Limit resendPerAccount,
        Limit passwordResetPerIp,
        Limit passwordResetPerAccount,
        Limit tokenPerIp,
        Lockout lockout) {

    public RateLimitProperties {
        Objects.requireNonNull(loginPerIp, "auth.rate-limit.login-per-ip is required");
        Objects.requireNonNull(loginPerAccount, "auth.rate-limit.login-per-account is required");
        Objects.requireNonNull(registerPerIp, "auth.rate-limit.register-per-ip is required");
        Objects.requireNonNull(resendPerIp, "auth.rate-limit.resend-per-ip is required");
        Objects.requireNonNull(resendPerAccount, "auth.rate-limit.resend-per-account is required");
        Objects.requireNonNull(passwordResetPerIp, "auth.rate-limit.password-reset-per-ip is required");
        Objects.requireNonNull(passwordResetPerAccount, "auth.rate-limit.password-reset-per-account is required");
        Objects.requireNonNull(tokenPerIp, "auth.rate-limit.token-per-ip is required");
        Objects.requireNonNull(lockout, "auth.rate-limit.lockout is required");
    }

    /**
     * At most {@code requests} per {@code period}, refilled gradually.
     *
     * @param requests how many requests the period allows
     * @param period the time window
     */
    public record Limit(int requests, Duration period) {

        public Limit {
            if (requests < 1 || period == null || period.isNegative() || period.isZero()) {
                throw new IllegalArgumentException("A rate limit needs requests >= 1 and a positive period");
            }
        }
    }

    /**
     * After {@code maxFailures} failed logins for one e-mail within {@code window}, that e-mail cannot log in for
     * {@code duration}, even with the right password.
     *
     * @param maxFailures failed attempts that trigger the lockout
     * @param window how long failed attempts are counted
     * @param duration how long the lockout lasts
     */
    public record Lockout(int maxFailures, Duration window, Duration duration) {

        public Lockout {
            if (maxFailures < 1
                    || window == null
                    || duration == null
                    || !window.isPositive()
                    || !duration.isPositive()) {
                throw new IllegalArgumentException("A lockout needs max-failures >= 1 and positive durations");
            }
        }
    }
}
