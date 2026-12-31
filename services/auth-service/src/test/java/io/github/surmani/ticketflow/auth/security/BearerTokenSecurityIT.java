package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import io.github.surmani.ticketflow.auth.jwt.JwtProperties;
import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Attacks on bearer tokens through the whole HTTP stack: every forged, expired or altered token is refused on every
 * protected endpoint, and a valid token without the right role gets 403. A correctly signed control token proves the
 * forged ones fail for the reason under test, not for an unrelated one.
 */
@AuthServiceIntegrationTest
class BearerTokenSecurityIT {

    private static final List<String> PROTECTED =
            List.of("/api/v1/users/me", "/api/v1/admin/users", "/api/v1/admin/audit-events");
    private static final List<String> ADMIN_ONLY = List.of("/api/v1/admin/users", "/api/v1/admin/audit-events");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private RSAKey signingKey;

    @Autowired
    private JwtProperties jwt;

    @Autowired
    private UserRepository users;

    private User admin;

    @BeforeEach
    void createAdmin() {
        users.deleteAll();
        // The password hash is never used: these tests only send tokens.
        User user = User.register("token-admin@example.com", "{noop}not-used");
        user.changeStatus(UserStatus.ACTIVE);
        user.grantRole(Role.ADMIN);
        admin = users.saveAndFlush(user);
    }

    @Test
    void correctlySignedTokenIsAccepted() throws JOSEException {
        String token = rs256(signingKey, claims(UnaryOperator.identity()));

        for (String uri : PROTECTED) {
            assertThat(get(uri, token)).as(uri).hasStatus(200);
        }
    }

    @Test
    void expiredTokenIsRefused() throws JOSEException {
        Instant past = Instant.now().minus(Duration.ofHours(2));
        String token = rs256(
                signingKey,
                claims(c -> c.issueTime(Date.from(past)).expirationTime(Date.from(past.plus(Duration.ofMinutes(15))))));

        assertRefusedEverywhere(token, "expired");
    }

    @Test
    void tokenWithAnAlteredPayloadIsRefused() throws JOSEException {
        // A real customer token whose payload is changed to claim the admin role; the signature no longer matches.
        String[] parts = rs256(signingKey, claims(c -> c.claim("roles", List.of("CUSTOMER"))))
                .split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("[\"CUSTOMER\"]", "[\"ADMIN\",\"CUSTOMER\"]");
        String tampered = parts[0] + "." + base64Url(payload) + "." + parts[2];

        assertRefusedEverywhere(tampered, "altered payload");
    }

    @Test
    void tokenWithAnAlteredSignatureIsRefused() throws JOSEException {
        String token = rs256(signingKey, claims(UnaryOperator.identity()));
        char last = token.charAt(token.length() - 2);
        String tampered =
                token.substring(0, token.length() - 2) + (last == 'A' ? 'B' : 'A') + token.charAt(token.length() - 1);

        assertRefusedEverywhere(tampered, "altered signature");
    }

    @Test
    void tokenSignedWithAnotherKeyIsRefused() throws JOSEException {
        // Same key id, so only the signature check can tell them apart.
        RSAKey attackerKey =
                new RSAKeyGenerator(2048).keyID(signingKey.getKeyID()).generate();

        assertRefusedEverywhere(rs256(attackerKey, claims(UnaryOperator.identity())), "another key");
    }

    @Test
    void tokenWithAnUnknownOrMissingKeyIdIsRefused() throws JOSEException {
        RSAKey attackerKey = new RSAKeyGenerator(2048).keyID("attacker-key").generate();
        RSAKey attackerKeyWithoutId = new RSAKeyGenerator(2048).generate();

        assertRefusedEverywhere(rs256(attackerKey, claims(UnaryOperator.identity())), "unknown kid");
        assertRefusedEverywhere(rs256(attackerKeyWithoutId, claims(UnaryOperator.identity())), "missing kid");
    }

    @Test
    void unsignedTokenIsRefused() {
        assertRefusedEverywhere(new PlainJWT(claims(UnaryOperator.identity())).serialize(), "alg none");
    }

    @Test
    void algorithmConfusionWithThePublicKeyIsRefused() throws JOSEException {
        // Classic attack: sign with HS256 using the public key (which anyone can get from the JWKS) as the secret.
        SignedJWT forged = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256)
                        .keyID(signingKey.getKeyID())
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims(UnaryOperator.identity()));
        forged.sign(new MACSigner(signingKey.toPublicJWK().toRSAPublicKey().getEncoded()));

        assertRefusedEverywhere(forged.serialize(), "HS256 with the public key");
    }

    @Test
    void tokenForAnotherIssuerOrAudienceIsRefused() throws JOSEException {
        assertRefusedEverywhere(rs256(signingKey, claims(c -> c.issuer("https://evil.example"))), "wrong issuer");
        assertRefusedEverywhere(rs256(signingKey, claims(c -> c.audience("another-service"))), "wrong audience");
    }

    @Test
    void validTokenWithoutTheAdminRoleGets403() throws JOSEException {
        String customerToken = rs256(signingKey, claims(c -> c.claim("roles", List.of("CUSTOMER", "ORGANIZER"))));

        for (String uri : ADMIN_ONLY) {
            assertThat(get(uri, customerToken)).as(uri).hasStatus(403);
        }
        assertThat(get("/api/v1/users/me", customerToken)).hasStatus(200);
    }

    @Test
    void tokenIsOnlyAcceptedInTheAuthorizationHeader() throws JOSEException {
        String token = rs256(signingKey, claims(UnaryOperator.identity()));

        // Tokens in URLs end up in logs, browser history and Referer headers.
        assertThat(mvc.get().uri("/api/v1/users/me?access_token=" + token)).hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Basic " + token))
                .hasStatus(401);
    }

    private void assertRefusedEverywhere(String token, String reason) {
        for (String uri : PROTECTED) {
            MvcTestResult result = get(uri, token);
            assertThat(result).as(reason + " on " + uri).hasStatus(401);
            assertThat(result.getResponse().getHeader("WWW-Authenticate"))
                    .as(reason + " on " + uri)
                    .startsWith("Bearer")
                    .contains("invalid_token");
        }
    }

    private MvcTestResult get(String uri, String token) {
        return mvc.get().uri(uri).header("Authorization", "Bearer " + token).exchange();
    }

    /** Claims of a valid admin access token, changed by {@code change}. */
    private JWTClaimsSet claims(UnaryOperator<JWTClaimsSet.Builder> change) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .issuer(jwt.issuer())
                .audience(jwt.audience())
                .subject(admin.getId().toString())
                .claim("roles", List.of("ADMIN", "CUSTOMER"))
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofMinutes(15))));
        return change.apply(builder).build();
    }

    private static String rs256(RSAKey key, JWTClaimsSet claims) throws JOSEException {
        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(key.getKeyID())
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims);
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }

    private static String base64Url(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
