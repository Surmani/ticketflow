package io.github.surmani.ticketflow.event.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    private static final URI JWKS = URI.create("http://localhost:8081/.well-known/jwks.json");

    @Test
    void acceptsAnHttpJwksAndDefaultsTheTimeout() {
        JwtProperties properties = new JwtProperties(JWKS, "http://localhost:8081", "ticketflow", null, null);

        assertThat(properties.jwksTimeout()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void refusesAMissingOrNonHttpJwksUri() {
        assertThatThrownBy(() -> new JwtProperties(null, "i", "a", null, null)).hasMessageContaining("jwk-set-uri");
        assertThatThrownBy(() -> new JwtProperties(URI.create("file:/etc/keys.json"), "i", "a", null, null))
                .hasMessageContaining("jwk-set-uri");
    }

    @Test
    void requiresIssuerAndAudience() {
        assertThatThrownBy(() -> new JwtProperties(JWKS, " ", "ticketflow", null, null))
                .hasMessageContaining("issuer");
        assertThatThrownBy(() -> new JwtProperties(JWKS, "http://localhost:8081", null, null, null))
                .hasMessageContaining("audience");
    }

    @Test
    void refreshIntervalDefaultsTo30Seconds() {
        assertThat(new JwtProperties(JWKS, "i", "a", null, null).jwksMinRefreshInterval())
                .isEqualTo(Duration.ofSeconds(30));
        assertThat(new JwtProperties(JWKS, "i", "a", null, Duration.ofSeconds(5)).jwksMinRefreshInterval())
                .isEqualTo(Duration.ofSeconds(5));
        assertThat(new JwtProperties(JWKS, "i", "a", null, Duration.ZERO).jwksMinRefreshInterval())
                .isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void zeroOrNegativeTimeoutFallsBackToTheDefault() {
        assertThat(new JwtProperties(JWKS, "i", "a", Duration.ZERO, null).jwksTimeout())
                .isEqualTo(Duration.ofSeconds(3));
        assertThat(new JwtProperties(JWKS, "i", "a", Duration.ofMillis(-1), null).jwksTimeout())
                .isEqualTo(Duration.ofSeconds(3));
    }
}
