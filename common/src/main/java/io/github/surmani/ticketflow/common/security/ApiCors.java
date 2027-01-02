package io.github.surmani.ticketflow.common.security;

import java.time.Duration;
import java.util.List;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * CORS for the frontend: exact origins only, bearer tokens instead of cookies (no credentials), and only the methods
 * and headers the APIs use.
 */
public final class ApiCors {

    private ApiCors() {}

    /**
     * Checks a configured list of origins and returns it trimmed, without empty entries.
     *
     * @param property the configuration key, used in the error message
     * @throws IllegalArgumentException if an entry is a wildcard, {@code null} or not an exact
     *     {@code scheme://host[:port]}
     */
    public static List<String> exactOrigins(List<String> origins, String property) {
        List<String> cleaned = origins == null
                ? List.of()
                : origins.stream().map(String::strip).filter(o -> !o.isEmpty()).toList();
        for (String origin : cleaned) {
            if (origin.contains("*") || origin.equalsIgnoreCase("null") || !origin.matches("https?://[^/\\s]+")) {
                throw new IllegalArgumentException(
                        property + " must list exact origins (scheme://host[:port]), not: " + origin);
            }
        }
        return cleaned;
    }

    /** A CORS source for every path that allows the given exact origins and methods. */
    public static CorsConfigurationSource source(List<String> allowedOrigins, List<String> allowedMethods) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(allowedOrigins);
        cors.setAllowedMethods(allowedMethods);
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Retry-After"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }
}
