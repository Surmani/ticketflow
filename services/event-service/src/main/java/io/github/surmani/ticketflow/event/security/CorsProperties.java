package io.github.surmani.ticketflow.event.security;

import io.github.surmani.ticketflow.common.security.ApiCors;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Browser origins allowed to call the API ({@code event.cors.allowed-origins}, from
 * {@code EVENT_CORS_ALLOWED_ORIGINS}).
 *
 * @param allowedOrigins exact origins such as {@code https://tickets.example.com}; wildcards are refused
 */
@ConfigurationProperties("event.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = ApiCors.exactOrigins(allowedOrigins, "event.cors.allowed-origins");
    }
}
