package io.github.surmani.ticketflow.auth.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Starts the whole service with MockMvc against a real PostgreSQL and a real SMTP server (Mailpit) and a real Redis.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
// Tests use a temporary in-memory signing key: no key file is ever needed or committed.
// Rate limits are raised so that tests sharing one IP and one e-mail do not block each other; RateLimitIT tests them.
@SpringBootTest(
        properties = {
            "auth.jwt.ephemeral-key=true",
            "auth.rate-limit.login-per-ip.requests=100000",
            "auth.rate-limit.login-per-account.requests=100000",
            "auth.rate-limit.register-per-ip.requests=100000",
            "auth.rate-limit.resend-per-ip.requests=100000",
            "auth.rate-limit.resend-per-account.requests=100000",
            "auth.rate-limit.password-reset-per-ip.requests=100000",
            "auth.rate-limit.password-reset-per-account.requests=100000",
            "auth.rate-limit.token-per-ip.requests=100000",
            "auth.rate-limit.lockout.max-failures=100000"
        })
@AutoConfigureMockMvc
@Import({PostgresTestcontainer.class, MailpitTestcontainer.class, RedisTestcontainer.class})
public @interface AuthServiceIntegrationTest {}
