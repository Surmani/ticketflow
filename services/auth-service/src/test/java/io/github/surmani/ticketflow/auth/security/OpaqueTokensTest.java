package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OpaqueTokensTest {

    @Test
    void generatesUrlSafe256BitTokens() {
        String token = OpaqueTokens.generate();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(OpaqueTokens.hasValidFormat(token)).isTrue();
    }

    @Test
    void generatesDifferentTokensEveryTime() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            tokens.add(OpaqueTokens.generate());
        }
        assertThat(tokens).hasSize(1_000);
    }

    @Test
    void hashIsSha256HexAndDeterministic() {
        String token = OpaqueTokens.generate();

        assertThat(OpaqueTokens.hash(token))
                .hasSize(64)
                .matches("[0-9a-f]+")
                .isEqualTo(OpaqueTokens.hash(token))
                .doesNotContain(token);
        // Known SHA-256 test vector
        assertThat(OpaqueTokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void rejectsMalformedTokens() {
        assertThat(OpaqueTokens.hasValidFormat(null)).isFalse();
        assertThat(OpaqueTokens.hasValidFormat("")).isFalse();
        assertThat(OpaqueTokens.hasValidFormat("short")).isFalse();
        assertThat(OpaqueTokens.hasValidFormat("a".repeat(42) + "=")).isFalse();
        assertThat(OpaqueTokens.hasValidFormat("' or 1=1 --" + "a".repeat(32))).isFalse();
    }
}
