package io.github.surmani.ticketflow.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@AuthServiceIntegrationTest
class ExpiredTokenCleanupIT {

    private static final String[] TABLES = {"email_verification_tokens", "password_reset_tokens"};

    @Autowired
    private ExpiredTokenCleanup cleanup;

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;

    @BeforeEach
    void createUser() {
        users.deleteAll();
        userId = users.saveAndFlush(
                        User.register("lucas@example.com", "{argon2id}$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA"))
                .getId();
    }

    @Test
    void deletesOnlyTokensExpiredLongerAgoThanTheRetention() {
        for (String table : TABLES) {
            insert(table, "now() - interval '8 days'");
            insert(table, "now() - interval '1 day'");
            insert(table, "now() + interval '1 hour'");
        }
        insertRefresh("now() - interval '8 days'");
        insertRefresh("now() + interval '1 day'");

        assertThat(cleanup.deleteExpiredTokens()).isEqualTo(3);

        for (String table : TABLES) {
            assertThat(count(table)).as(table).isEqualTo(2);
        }
        assertThat(count("refresh_tokens")).isEqualTo(1);
        assertThat(cleanup.deleteExpiredTokens()).as("idempotent").isZero();
    }

    private void insert(String table, String expiresAt) {
        jdbc.update(
                "insert into " + table + " (id, user_id, token_hash, expires_at, created_at) values (?, ?, ?, "
                        + expiresAt + ", now() - interval '10 days')",
                UUID.randomUUID(),
                userId,
                randomHash());
    }

    private void insertRefresh(String expiresAt) {
        jdbc.update(
                "insert into refresh_tokens (id, user_id, family_id, token_hash, expires_at, created_at)"
                        + " values (?, ?, ?, ?, " + expiresAt + ", now() - interval '10 days')",
                UUID.randomUUID(),
                userId,
                UUID.randomUUID(),
                randomHash());
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private static String randomHash() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }
}
