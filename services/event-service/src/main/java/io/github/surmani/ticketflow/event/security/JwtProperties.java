package io.github.surmani.ticketflow.event.security;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How access tokens issued by the auth-service are checked ({@code event.jwt.*}).
 *
 * @param jwkSetUri the auth-service's public keys ({@code /.well-known/jwks.json}); never a private key
 * @param issuer the expected {@code iss} claim (the auth-service's {@code AUTH_JWT_ISSUER})
 * @param audience the expected {@code aud} claim
 * @param jwksTimeout connect and read timeout when fetching the keys, so a slow auth-service cannot hold requests
 * @param jwksMinRefreshInterval minimum time between two fetches of the keys, so tokens with made-up key ids cannot
 *     make this service flood the auth-service
 */
@ConfigurationProperties("event.jwt")
public record JwtProperties(
        URI jwkSetUri, String issuer, String audience, Duration jwksTimeout, Duration jwksMinRefreshInterval) {

    public JwtProperties {
        if (jwkSetUri == null || !("https".equals(jwkSetUri.getScheme()) || "http".equals(jwkSetUri.getScheme()))) {
            throw new IllegalArgumentException("event.jwt.jwk-set-uri must be an http(s) URL");
        }
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalArgumentException("event.jwt.issuer and event.jwt.audience are required");
        }
        if (jwksTimeout == null || jwksTimeout.isNegative() || jwksTimeout.isZero()) {
            jwksTimeout = Duration.ofSeconds(3);
        }
        if (jwksMinRefreshInterval == null || jwksMinRefreshInterval.isNegative() || jwksMinRefreshInterval.isZero()) {
            jwksMinRefreshInterval = Duration.ofSeconds(30);
        }
    }
}
