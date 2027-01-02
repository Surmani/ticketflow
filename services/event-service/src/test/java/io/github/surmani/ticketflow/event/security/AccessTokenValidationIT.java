package io.github.surmani.ticketflow.event.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Tokens are checked against the auth-service's JWKS: forged, expired or foreign tokens are refused with 401, and a key
 * rotation in the auth-service is picked up without a restart.
 */
@EventServiceIntegrationTest
class AccessTokenValidationIT {

    private static final String ADMIN_ROUTE = "/api/v1/admin/events";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAuthServer authServer;

    @Test
    void validAdminTokenIsAccepted() {
        assertThat(call(authServer.token("ADMIN"))).hasStatus(200);
    }

    @Test
    void expiredTokenIsRefused() {
        Instant past = Instant.now().minus(Duration.ofHours(2));
        assertRefused(authServer.token(claims -> claims.claim("roles", List.of("ADMIN"))
                .issueTime(Date.from(past))
                .expirationTime(Date.from(past.plus(Duration.ofMinutes(15))))));
    }

    @Test
    void tokenFromAnotherIssuerOrForAnotherAudienceIsRefused() {
        assertRefused(authServer.token(
                claims -> claims.claim("roles", List.of("ADMIN")).issuer("https://evil.example")));
        assertRefused(authServer.token(
                claims -> claims.claim("roles", List.of("ADMIN")).audience("another-api")));
    }

    @Test
    void tokenSignedWithAnotherKeyIsRefused() {
        RSAKey attacker = new RSAKey.Builder(TestAuthServer.newKey())
                .keyID(authServer.currentKey().getKeyID())
                .build();
        assertRefused(TestAuthServer.sign(attacker, adminClaims()));
        assertRefused(TestAuthServer.sign(TestAuthServer.newKey(), adminClaims()));
    }

    @Test
    void alteredTokenIsRefused() {
        String[] parts = authServer.token("CUSTOMER").split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("[\"CUSTOMER\"]", "[\"ADMIN\"]");
        String encoded =
                Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        assertRefused(parts[0] + "." + encoded + "." + parts[2]);
    }

    @Test
    void unsignedAndHmacTokensAreRefused() throws Exception {
        assertRefused(new PlainJWT(adminClaims()).serialize());

        // Algorithm confusion: HS256 with the public key (anyone can read it from the JWKS) as the secret.
        SignedJWT forged = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .keyID(authServer.currentKey().getKeyID())
                        .type(JOSEObjectType.JWT)
                        .build(),
                adminClaims());
        forged.sign(new MACSigner(authServer.currentKey().toRSAPublicKey().getEncoded()));
        assertRefused(forged.serialize());
    }

    @Test
    void keyRotationInTheAuthServiceNeedsNoRestart() {
        assertThat(call(authServer.token("ADMIN"))).hasStatus(200);
        String signedWithOldKey = authServer.token("ADMIN");

        authServer.rotateKey();
        String signedWithNewKey = authServer.token("ADMIN");

        // Picked up without a restart, at most one refresh interval (2 s in tests, 30 s by default) later.
        await().atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(500))
                .untilAsserted(() -> assertThat(call(signedWithNewKey)).hasStatus(200));
        assertRefused(signedWithOldKey);
    }

    @Test
    void tokensWithRandomKeyIdsCannotFloodTheAuthService() {
        // Warm up: the current key is known, so valid tokens need no more JWKS requests.
        assertThat(call(authServer.token("ADMIN"))).hasStatus(200);
        int before = authServer.jwksRequests();

        RSAKey attackerKey = TestAuthServer.newKey();
        for (int i = 0; i < 30; i++) {
            RSAKey withMadeUpId = new RSAKey.Builder(attackerKey)
                    .keyID(UUID.randomUUID().toString())
                    .build();
            assertRefused(TestAuthServer.sign(withMadeUpId, adminClaims()));
        }

        // The rate limiter allows at most 2 fetches per refresh interval (2 s in tests, 30 s by default).
        assertThat(authServer.jwksRequests() - before)
                .as("JWKS requests for 30 unknown key ids")
                .isLessThanOrEqualTo(2);
        assertThat(call(authServer.token("ADMIN")))
                .as("known key still accepted")
                .hasStatus(200);
    }

    private void assertRefused(String token) {
        MvcTestResult result = call(token);
        assertThat(result).hasStatus(401);
        assertThat(result.getResponse().getHeader("WWW-Authenticate"))
                .startsWith("Bearer")
                .contains("invalid_token");
    }

    private MvcTestResult call(String token) {
        return mvc.get()
                .uri(ADMIN_ROUTE)
                .header("Authorization", "Bearer " + token)
                .exchange();
    }

    private static JWTClaimsSet adminClaims() {
        return TestAuthServer.validClaims().claim("roles", List.of("ADMIN")).build();
    }
}
