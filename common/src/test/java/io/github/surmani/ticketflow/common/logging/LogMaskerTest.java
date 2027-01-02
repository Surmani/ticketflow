package io.github.surmani.ticketflow.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogMaskerTest {

    @Test
    void masksSecretsInJsonAndKeyValueForm() {
        assertThat(LogMasker.mask(
                        "body={\"email\":\"x\",\"password\":\"hunter2 hunter2\",\"newPassword\":\"abc\\\"def\"}"))
                .contains("\"password\":\"[REDACTED]\"")
                .contains("\"newPassword\":\"[REDACTED]\"")
                .doesNotContain("hunter2")
                .doesNotContain("abc");
        assertThat(LogMasker.mask("jdbc:postgresql://db/auth?user=app&password=s3cr3t&ssl=true"))
                .isEqualTo("jdbc:postgresql://db/auth?user=app&password=[REDACTED]&ssl=true");
        assertThat(LogMasker.mask("refreshToken: abcdefABCDEF0123456789_-xyz, next"))
                .isEqualTo("refreshToken: [REDACTED], next");
        assertThat(LogMasker.mask("link https://app/verify-email#token=Zm9vYmFyYmF6cXV4"))
                .endsWith("#token=[REDACTED]");
        assertThat(LogMasker.mask("{\"cvv\":\"123\",\"cardNumber\":\"4111111111111111\"}"))
                .doesNotContain("123\"")
                .doesNotContain("4111");
    }

    @Test
    void unquotedPassphrasesAreMaskedUpToTheNextSeparator() {
        assertThat(LogMasker.mask("password=correct horse battery staple, user=app"))
                .isEqualTo("password=[REDACTED], user=app");
        assertThat(LogMasker.mask("secret: two words\nnext line")).isEqualTo("secret: [REDACTED]\nnext line");
        assertThat(LogMasker.mask("token=abc then text"))
                .as("tokens have no spaces")
                .isEqualTo("token=[REDACTED] then text");
    }

    @Test
    void masksBearerTokensAndJwts() {
        String jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjMifQ.c2lnbmF0dXJlLXNpZ25hdHVyZQ";

        assertThat(LogMasker.mask("Authorization: Bearer " + jwt))
                .doesNotContain("eyJ")
                .doesNotContain("c2ln");
        assertThat(LogMasker.mask("token was " + jwt + " end")).isEqualTo("token was [JWT] end");
        assertThat(LogMasker.mask("header bearer abc.def-ghi")).isEqualTo("header bearer [REDACTED]");
    }

    @Test
    void masksCardNumbersThatPassTheLuhnCheckOnly() {
        assertThat(LogMasker.mask("paid with 4111 1111 1111 1111 today")).isEqualTo("paid with [CARD ****1111] today");
        assertThat(LogMasker.mask("card 5500-0000-0000-0004")).isEqualTo("card [CARD ****0004]");
        // Ids, timestamps and other digit runs are left alone.
        assertThat(LogMasker.mask("order 1234567890123 at 1798509020")).isEqualTo("order 1234567890123 at 1798509020");
        assertThat(LogMasker.mask("userId=01a2bf80-6108-75ff-b67b-6adb9d2f6f81"))
                .isEqualTo("userId=01a2bf80-6108-75ff-b67b-6adb9d2f6f81");
    }

    @Test
    void masksEmailAddresses() {
        assertThat(LogMasker.mask("could not send to lucas.surmani@example.com.br"))
                .isEqualTo("could not send to l***@example.com.br");
    }

    @Test
    void leavesOrdinaryTextAlone() {
        String text = "Login succeeded: userId=01a2bf80-6108-75ff-b67b-6adb9d2f6f81, limit=login-ip, status=ACTIVE";
        assertThat(LogMasker.mask(text)).isEqualTo(text);
        assertThat(LogMasker.mask(null)).isNull();
        assertThat(LogMasker.mask("")).isEmpty();
        assertThat(LogMasker.mask("Password reset link issued")).isEqualTo("Password reset link issued");
    }

    @Test
    void longQuotedValuesDoNotBreakMasking() {
        String huge = "x".repeat(50_000) + "\\\"" + "y".repeat(50_000);

        assertThat(LogMasker.mask("{\"password\":\"" + huge + "\"} after"))
                .isEqualTo("{\"password\":\"[REDACTED]\"} after");
        assertThat(LogMasker.mask("note: " + "z".repeat(200_000))).hasSize(200_006);
    }

    @Test
    void luhn() {
        assertThat(LogMasker.passesLuhn("4111111111111111")).isTrue();
        assertThat(LogMasker.passesLuhn("4111111111111112")).isFalse();
    }
}
