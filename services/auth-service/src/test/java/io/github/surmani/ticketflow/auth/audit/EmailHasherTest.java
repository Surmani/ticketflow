package io.github.surmani.ticketflow.auth.audit;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class EmailHasherTest {

    // Test-only keys: plain words, not secrets.
    private static final String KEY = "test key for the audit email hmac one";
    private static final String OTHER_KEY = "another test key for the audit email hmac";

    @Test
    void sameEmailInAnySpellingGivesTheSameValue() {
        EmailHasher hasher = EmailHasher.withKey(KEY);
        String hash = hasher.hash("ana@example.com");

        assertThat(hash).matches("[0-9a-f]{64}").doesNotContain("ana");
        assertThat(hasher.hash("  ANA@Example.COM ")).isEqualTo(hash);
        assertThat(hasher.hash("bia@example.com")).isNotEqualTo(hash);
    }

    @Test
    void valueCannotBeCheckedWithoutTheKey() throws Exception {
        String plainSha256 = HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256").digest("ana@example.com".getBytes(UTF_8)));

        assertThat(EmailHasher.withKey(KEY).hash("ana@example.com"))
                .isNotEqualTo(EmailHasher.withKey(OTHER_KEY).hash("ana@example.com"))
                .as("not a plain SHA-256 that anyone can compute")
                .isNotEqualTo(plainSha256);
    }

    @Test
    void shortKeyIsRefusedWithoutPrintingIt() {
        assertThatThrownBy(() -> EmailHasher.withKey("too short"))
                .hasMessageContaining("at least 32 bytes")
                .hasMessageNotContaining("too short");
    }

    @Test
    void keyIsRequiredInProduction() {
        MockEnvironment production = new MockEnvironment();
        production.setActiveProfiles("prod");

        assertThatThrownBy(() -> new EmailHasher("", production)).hasMessageContaining("required in production");
    }

    @Test
    void withoutKeyOutsideProductionATemporaryKeyIsUsed() {
        EmailHasher first = new EmailHasher("", new MockEnvironment());
        EmailHasher second = new EmailHasher("", new MockEnvironment());

        assertThat(first.hash("ana@example.com")).isEqualTo(first.hash("ana@example.com"));
        assertThat(first.hash("ana@example.com")).isNotEqualTo(second.hash("ana@example.com"));
    }
}
