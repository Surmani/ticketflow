package io.github.surmani.ticketflow.auth.security;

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
        allowedOrigins = allowedOrigins == null
                ? List.of()
                : allowedOrigins.stream()
                        .map(String::strip)
                        .filter(origin -> !origin.isEmpty())
                        .toList();
        for (String origin : allowedOrigins) {
            if (origin.contains("*") || origin.equalsIgnoreCase("null") || !origin.matches("https?://[^/\\s]+")) {
                throw new IllegalArgumentException(
                        "auth.cors.allowed-origins must list exact origins (scheme://host[:port]), not: " + origin);
            }
        }
    }
}
