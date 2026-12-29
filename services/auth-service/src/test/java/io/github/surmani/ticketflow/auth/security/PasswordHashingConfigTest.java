package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordHashingConfigTest {

    private final PasswordEncoder encoder = new PasswordHashingConfig().passwordEncoder();

    @Test
    void hashesWithArgon2idUsingOwaspParameters() {
        String hash = encoder.encode("correct horse battery staple");

        assertThat(hash).startsWith("{argon2id}$argon2id$v=19$m=19456,t=2,p=1$");
        assertThat(hash).doesNotContain("correct horse");
        assertThat(hash.length()).isLessThanOrEqualTo(255);
    }

    @Test
    void matchesOnlyTheRightPassword() {
        String hash = encoder.encode("correct horse battery staple");

        assertThat(encoder.matches("correct horse battery staple", hash)).isTrue();
        assertThat(encoder.matches("Correct horse battery staple", hash)).isFalse();
    }

    @Test
    void usesARandomSaltForEveryHash() {
        assertThat(encoder.encode("correct horse battery staple"))
                .isNotEqualTo(encoder.encode("correct horse battery staple"));
    }

    @Test
    void currentHashesDoNotNeedUpgrade() {
        assertThat(encoder.upgradeEncoding(encoder.encode("correct horse battery staple")))
                .isFalse();
    }
}
