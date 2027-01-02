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
        JwtProperties properties = new JwtProperties(JWKS, "http://localhost:8081", "ticketflow", null);

        assertThat(properties.jwksTimeout()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void refusesAMissingOrNonHttpJwksUri() {
        assertThatThrownBy(() -> new JwtProperties(null, "i", "a", null)).hasMessageContaining("jwk-set-uri");
        assertThatThrownBy(() -> new JwtProperties(URI.create("file:/etc/keys.json"), "i", "a", null))
                .hasMessageContaining("jwk-set-uri");
    }

    @Test
    void requiresIssuerAndAudience() {
        assertThatThrownBy(() -> new JwtProperties(JWKS, " ", "ticketflow", null))
                .hasMessageContaining("issuer");
        assertThatThrownBy(() -> new JwtProperties(JWKS, "http://localhost:8081", null, null))
                .hasMessageContaining("audience");
    }

    @Test
    void zeroOrNegativeTimeoutFallsBackToTheDefault() {
        assertThat(new JwtProperties(JWKS, "i", "a", Duration.ZERO).jwksTimeout())
                .isEqualTo(Duration.ofSeconds(3));
        assertThat(new JwtProperties(JWKS, "i", "a", Duration.ofMillis(-1)).jwksTimeout())
                .isEqualTo(Duration.ofSeconds(3));
    }
}
