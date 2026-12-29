package io.github.surmani.ticketflow.auth.verification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VerificationTokensTest {

    @Test
    void generatesUrlSafe256BitTokens() {
        String token = VerificationTokens.generate();

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(VerificationTokens.hasValidFormat(token)).isTrue();
    }

    @Test
    void generatesDifferentTokensEveryTime() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            tokens.add(VerificationTokens.generate());
        }
        assertThat(tokens).hasSize(1_000);
    }

    @Test
    void hashIsSha256HexAndDeterministic() {
        String token = VerificationTokens.generate();

        assertThat(VerificationTokens.hash(token))
                .hasSize(64)
                .matches("[0-9a-f]+")
                .isEqualTo(VerificationTokens.hash(token))
                .doesNotContain(token);
        // Known SHA-256 test vector
        assertThat(VerificationTokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void rejectsMalformedTokens() {
        assertThat(VerificationTokens.hasValidFormat(null)).isFalse();
        assertThat(VerificationTokens.hasValidFormat("")).isFalse();
        assertThat(VerificationTokens.hasValidFormat("short")).isFalse();
        assertThat(VerificationTokens.hasValidFormat("a".repeat(42) + "=")).isFalse();
        assertThat(VerificationTokens.hasValidFormat("' or 1=1 --" + "a".repeat(32)))
                .isFalse();
    }
}
