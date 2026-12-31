package io.github.surmani.ticketflow.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Guards the structure of application.yml: a property nested under the wrong key is silently ignored by Spring, and
 * environment variables bind by name even then, so the other tests would not notice.
 */
class ApplicationYamlTest {

    @Test
    void securitySettingsAreUnderTheExpectedKeys() throws IOException {
        List<PropertySource<?>> sources =
                new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"));
        EnumerablePropertySource<?> yaml = (EnumerablePropertySource<?>) sources.getFirst();

        assertThat(yaml.getPropertyNames())
                .contains(
                        "auth.jwt.issuer",
                        "auth.jwt.audience",
                        "auth.jwt.access-token-ttl",
                        "auth.jwt.private-key-location",
                        "auth.jwt.ephemeral-key",
                        "auth.refresh-token.ttl",
                        "auth.audit.retention",
                        "auth.audit.cleanup-cron",
                        "auth.cors.allowed-origins",
                        "auth.http.max-request-body",
                        "server.error.include-stacktrace",
                        "auth.password-reset.token-validity",
                        "auth.token-cleanup.retention",
                        "auth.token-cleanup.cron",
                        "auth.rate-limit.login-per-ip.requests",
                        "auth.rate-limit.login-per-account.period",
                        "auth.rate-limit.lockout.max-failures",
                        "spring.data.redis.password",
                        "auth.verification.token-validity",
                        "spring.datasource.password")
                .doesNotContain("auth.refresh-token.private-key-location", "auth.refresh-token.ephemeral-key");
        assertThat(yaml.getProperty("auth.jwt.private-key-location")).hasToString("${AUTH_JWT_PRIVATE_KEY_LOCATION:}");
        assertThat(yaml.getProperty("spring.data.redis.password")).hasToString("${REDIS_PASSWORD:}");
        assertThat(yaml.getProperty("auth.audit.email-hash-key")).hasToString("${AUTH_AUDIT_EMAIL_HASH_KEY:}");
        assertThat(yaml.getProperty("auth.admin-seed.email")).hasToString("${ADMIN_SEED_EMAIL:}");
        assertThat(yaml.getProperty("auth.admin-seed.password")).hasToString("${ADMIN_SEED_PASSWORD:}");
        assertThat(yaml.getProperty("auth.jwt.ephemeral-key")).hasToString("${AUTH_JWT_EPHEMERAL_KEY:false}");
    }
}
