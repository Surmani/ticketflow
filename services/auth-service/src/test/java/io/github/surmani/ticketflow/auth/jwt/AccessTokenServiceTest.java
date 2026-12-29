package io.github.surmani.ticketflow.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

class AccessTokenServiceTest {

    private static final JwtProperties PROPERTIES =
            new JwtProperties("http://localhost:8081", "ticketflow", Duration.ofMinutes(15), null, true);

    private final JwtKeyConfig config = new JwtKeyConfig();
    private final RSAKey key = config.jwtSigningKey(PROPERTIES);
    private final JwtDecoder decoder = decoder(key, PROPERTIES);

    @Test
    void issuesAnRs256TokenWithTheExpectedClaims() {
        User user = activeUser();
        AccessToken token = service(Clock.systemUTC(), PROPERTIES).issue(user);

        Jwt jwt = decoder.decode(token.value());

        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256").containsEntry("kid", key.getKeyID());
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getAudience()).containsExactly("ticketflow");
        assertThat(jwt.getIssuer()).hasToString("http://localhost:8081");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("CUSTOMER", "ORGANIZER");
        assertThat(jwt.getId()).isNotBlank();
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(token.expiresIn()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void tokenCarriesNoEmail() {
        AccessToken token = service(Clock.systemUTC(), PROPERTIES).issue(activeUser());

        String payload = new String(Base64.getUrlDecoder().decode(token.value().split("\\.")[1]));
        assertThat(payload).doesNotContain("lucas@example.com").doesNotContain("email");
        assertThat(token.toString()).doesNotContain(token.value());
    }

    @Test
    void expiredTokenIsRejected() {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC);
        AccessToken token = service(past, PROPERTIES).issue(activeUser());

        assertThatThrownBy(() -> decoder.decode(token.value())).isInstanceOf(JwtException.class);
    }

    @Test
    void wrongIssuerOrAudienceIsRejected() {
        AccessToken otherIssuer = service(
                        Clock.systemUTC(),
                        new JwtProperties("https://evil.example", "ticketflow", Duration.ofMinutes(15), null, true))
                .issue(activeUser());
        AccessToken otherAudience = service(
                        Clock.systemUTC(),
                        new JwtProperties("http://localhost:8081", "other-app", Duration.ofMinutes(15), null, true))
                .issue(activeUser());

        assertThatThrownBy(() -> decoder.decode(otherIssuer.value())).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> decoder.decode(otherAudience.value())).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        RSAKey otherKey = config.jwtSigningKey(PROPERTIES);
        AccessToken forged =
                new AccessTokenService(config.jwtEncoder(otherKey), PROPERTIES, Clock.systemUTC()).issue(activeUser());

        assertThatThrownBy(() -> decoder.decode(forged.value())).isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedPayloadIsRejected() {
        String[] parts = service(Clock.systemUTC(), PROPERTIES)
                .issue(activeUser())
                .value()
                .split("\\.");
        String adminPayload = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(new String(Base64.getUrlDecoder().decode(parts[1]))
                        .replace("CUSTOMER", "ADMIN")
                        .getBytes());

        assertThatThrownBy(() -> decoder.decode(parts[0] + "." + adminPayload + "." + parts[2]))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void unsignedTokenIsRejected() {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
        String payload = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(("{\"sub\":\"" + UUID.randomUUID()
                                + "\",\"iss\":\"http://localhost:8081\",\"aud\":[\"ticketflow\"],\"roles\":[\"ADMIN\"]}")
                        .getBytes());

        assertThatThrownBy(() -> decoder.decode(header + "." + payload + ".")).isInstanceOf(JwtException.class);
    }

    private AccessTokenService service(Clock clock, JwtProperties properties) {
        return new AccessTokenService(config.jwtEncoder(key), properties, clock);
    }

    private JwtDecoder decoder(RSAKey signingKey, JwtProperties properties) {
        try {
            return config.jwtDecoder(signingKey, properties);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static User activeUser() {
        User user = User.register("lucas@example.com", "{argon2id}$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA");
        user.grantRole(Role.ORGANIZER);
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}
