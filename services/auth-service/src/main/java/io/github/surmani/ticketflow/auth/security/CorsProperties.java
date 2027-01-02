package io.github.surmani.ticketflow.auth.security;

import io.github.surmani.ticketflow.common.security.ApiCors;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Browser origins allowed to call the API ({@code auth.cors.allowed-origins}, from {@code AUTH_CORS_ALLOWED_ORIGINS}).
 *
 * @param allowedOrigins exact origins such as {@code https://tickets.example.com}; wildcards are refused
 */
@ConfigurationProperties("auth.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = ApiCors.exactOrigins(allowedOrigins, "auth.cors.allowed-origins");
    }
}
