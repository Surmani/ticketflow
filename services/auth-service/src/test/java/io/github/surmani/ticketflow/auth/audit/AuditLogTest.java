package io.github.surmani.ticketflow.auth.audit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AuditLogTest {

    @Test
    void emailHashIsTheSameForAnySpellingAndRevealsNothing() {
        String hash = AuditLog.hashEmail("ana@example.com");

        assertThat(hash).matches("[0-9a-f]{64}").doesNotContain("ana");
        assertThat(AuditLog.hashEmail("  ANA@Example.COM ")).isEqualTo(hash);
        assertThat(AuditLog.hashEmail("bia@example.com")).isNotEqualTo(hash);
    }
}
