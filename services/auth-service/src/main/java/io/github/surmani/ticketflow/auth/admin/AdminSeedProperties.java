package io.github.surmani.ticketflow.auth.admin;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The first admin account, created at startup when both values are set ({@code ADMIN_SEED_EMAIL},
 * {@code ADMIN_SEED_PASSWORD}). Never commit them: they come from the environment or a secret manager.
 */
@ConfigurationProperties("auth.admin-seed")
public record AdminSeedProperties(String email, String password) {

    boolean isConfigured() {
        return email != null && !email.isBlank() && password != null && !password.isEmpty();
    }

    /** Never prints the password. */
    @Override
    public String toString() {
        return "AdminSeedProperties[email=<redacted>, password=<redacted>]";
    }
}
