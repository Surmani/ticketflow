package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    void loadsTheCommonPasswordsList() {
        assertThat(policy.commonPasswordCount()).isGreaterThan(40_000);
    }

    @Test
    void acceptsALongUncommonPassword() {
        assertThat(policy.violation("violet-tram-orbit-77")).isEmpty();
    }

    @Test
    void rejectsShortPasswords() {
        assertThat(policy.violation("Sh0rt!pass")).contains(PasswordPolicy.TOO_SHORT);
        assertThat(policy.violation(null)).contains(PasswordPolicy.TOO_SHORT);
    }

    @Test
    void rejectsTooLongPasswords() {
        assertThat(policy.violation("a".repeat(PasswordPolicy.MAX_LENGTH + 1))).contains(PasswordPolicy.TOO_LONG);
        assertThat(policy.violation("violet-tram-".repeat(10))).isEmpty();
    }

    @Test
    void countsCharactersNotBytes() {
        // 12 emoji: 24 UTF-16 chars, but 12 characters
        assertThat(policy.violation("🎫".repeat(12))).isEmpty();
        assertThat(policy.violation("🎫".repeat(11))).contains(PasswordPolicy.TOO_SHORT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"password1234", "PASSWORD1234", "qwertyuiop123", "iloveyou1234", "123456789012"})
    void rejectsCommonPasswordsIgnoringCase(String password) {
        assertThat(policy.violation(password)).contains(PasswordPolicy.TOO_COMMON);
    }
}
