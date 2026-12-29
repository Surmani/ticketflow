package io.github.surmani.ticketflow.auth.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.env.MockEnvironment;

class JwtKeyConfigTest {

    @TempDir
    Path dir;

    private final JwtKeyConfig config = new JwtKeyConfig();

    @Test
    void loadsThePrivateKeyAndDerivesThePublicKeyAndKeyId() throws Exception {
        PrivateKey key = TestKeys.rsaPrivateKey(2048);
        Path pem = TestKeys.writePem(dir, key);

        RSAKey jwk = config.jwtSigningKey(properties(new FileSystemResource(pem), false));

        assertThat(jwk.toRSAPrivateKey().getEncoded()).isEqualTo(key.getEncoded());
        assertThat(jwk.getKeyID())
                .isEqualTo(jwk.toPublicJWK().computeThumbprint().toString());
        assertThat(jwk.toPublicJWK().isPrivate()).isFalse();
        assertThat(jwk.toPublicJWK().toJSONString()).doesNotContain("\"d\"").doesNotContain("\"p\"");
    }

    @Test
    void sameKeyAlwaysGetsTheSameKeyId() throws Exception {
        Path pem = TestKeys.writePem(dir, TestKeys.rsaPrivateKey(2048));

        assertThat(config.jwtSigningKey(properties(new FileSystemResource(pem), false))
                        .getKeyID())
                .isEqualTo(config.jwtSigningKey(properties(new FileSystemResource(pem), false))
                        .getKeyID());
    }

    @Test
    void rejectsKeysShorterThan2048Bits() throws Exception {
        Path pem = TestKeys.writePem(dir, TestKeys.rsaPrivateKey(1024));

        assertThatThrownBy(() -> config.jwtSigningKey(properties(new FileSystemResource(pem), false)))
                .hasMessageContaining("2048");
    }

    @Test
    void failsWithoutAKeyUnlessEphemeralIsAllowed() {
        assertThatThrownBy(() -> config.jwtSigningKey(properties(null, false)))
                .hasMessageContaining("AUTH_JWT_PRIVATE_KEY_LOCATION");

        RSAKey ephemeral = config.jwtSigningKey(properties(null, true));
        assertThat(ephemeral.size()).isGreaterThanOrEqualTo(3072);
    }

    @Test
    void ephemeralKeyIsRefusedInProduction() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        MockEnvironment local = new MockEnvironment();

        assertThatThrownBy(() -> config.jwtSigningKey(properties(null, true), prod))
                .hasMessageContaining("cannot be used in production");
        assertThat(config.jwtSigningKey(properties(null, true), local)).isNotNull();
    }

    @Test
    void failsWhenTheConfiguredFileIsMissingOrInvalid() throws Exception {
        assertThatThrownBy(() ->
                        config.jwtSigningKey(properties(new FileSystemResource(dir.resolve("missing.pem")), true)))
                .hasMessageContaining("not found");

        Path garbage = Files.writeString(dir.resolve("garbage.pem"), "not a key");
        assertThatThrownBy(() -> config.jwtSigningKey(properties(new FileSystemResource(garbage), false)))
                .hasMessageContaining("PKCS#8")
                .hasMessageNotContaining("not a key");
    }

    private static JwtProperties properties(Resource location, boolean ephemeral) {
        return new JwtProperties("http://localhost:8081", "ticketflow", Duration.ofMinutes(15), location, ephemeral);
    }
}
