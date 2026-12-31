package io.github.surmani.ticketflow.auth.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Security events are recorded for every sensitive action, without sensitive data, and only admins can read them. */
@AuthServiceIntegrationTest
@TestPropertySource(properties = "auth.rate-limit.lockout.max-failures=3")
class AuditLogIT {

    private static final String PASSWORD = "amber kite harbor 58";
    private static final String CLIENT_IP = "203.0.113.9";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private AuditEventRepository events;

    @Autowired
    private AuditRetention retention;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EmailHasher emailHasher;

    private final JsonMapper json = JsonMapper.builder().build();

    private User admin;
    private User customer;
    private String adminToken;

    @BeforeEach
    void setUp() {
        users.deleteAll();
        String hash = passwordEncoder.encode(PASSWORD);
        admin = save("audit-admin-" + UUID.randomUUID() + "@example.com", hash, Role.ADMIN);
        customer = save("audit-customer-" + UUID.randomUUID() + "@example.com", hash);
        adminToken = login(admin.getEmail()).get("accessToken").asString();
        deleteAllEvents();
    }

    /** Test cleanup only: the database refuses to delete recent events, so the guard is lifted for a moment. */
    private void deleteAllEvents() {
        jdbc.execute("ALTER TABLE audit_events DISABLE TRIGGER audit_events_no_recent_delete");
        try {
            jdbc.update("DELETE FROM audit_events");
        } finally {
            jdbc.execute("ALTER TABLE audit_events ENABLE TRIGGER audit_events_no_recent_delete");
        }
    }

    @Test
    void loginsAreRecordedWithTheClientIpAndWithoutTheEmailOrPassword() {
        login(customer.getEmail());
        assertThat(loginResult(customer.getEmail(), "wrong-password-value-1")).hasStatus(401);

        assertThat(events.findAll())
                .extracting(AuditEvent::getType)
                .containsExactlyInAnyOrder(AuditEventType.LOGIN_SUCCEEDED, AuditEventType.LOGIN_FAILED);
        AuditEvent success = only(AuditEventType.LOGIN_SUCCEEDED);
        assertThat(success.getActorUserId()).isEqualTo(customer.getId());
        assertThat(success.getTargetUserId()).isEqualTo(customer.getId());
        assertThat(success.getClientIp()).isEqualTo(CLIENT_IP);
        AuditEvent failure = only(AuditEventType.LOGIN_FAILED);
        assertThat(failure.getTargetUserId())
                .as("never reveals whether the account exists")
                .isNull();
        assertThat(failure.getEmailHash())
                .isEqualTo(emailHasher.hash(customer.getEmail().toUpperCase()));
        assertThat(failure.getDetails()).isEqualTo("reason=BAD_CREDENTIALS");
        assertNoSensitiveData(customer.getEmail());
    }

    @Test
    void lockoutIsRecordedOnce() {
        String email = "locked-" + UUID.randomUUID() + "@example.com";
        for (int i = 0; i < 4; i++) {
            loginResult(email, "wrong-password-value-" + i);
        }

        assertThat(events.findAll().stream()
                        .filter(e -> e.getType() == AuditEventType.LOGIN_LOCKOUT_STARTED)
                        .toList())
                .singleElement()
                .satisfies(e -> assertThat(e.getEmailHash()).isEqualTo(emailHasher.hash(email)));
    }

    @Test
    void adminChangesRecordWhoChangedWhatForWhom() {
        assertThat(adminPut("/api/v1/admin/users/" + customer.getId() + "/roles/ORGANIZER"))
                .hasStatus(200);
        assertThat(adminPut("/api/v1/admin/users/" + customer.getId() + "/roles/ORGANIZER"))
                .as("granting a role the user already has changes nothing")
                .hasStatus(200);
        assertThat(mvc.delete()
                        .uri("/api/v1/admin/users/" + customer.getId() + "/roles/ORGANIZER")
                        .header("Authorization", "Bearer " + adminToken)
                        .with(clientIp()))
                .hasStatus(200);
        assertThat(mvc.put()
                        .uri("/api/v1/admin/users/" + customer.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}")
                        .with(clientIp()))
                .hasStatus(200);

        assertThat(only(AuditEventType.ROLE_GRANTED))
                .satisfies(e -> assertThat(e.getActorUserId()).isEqualTo(admin.getId()))
                .satisfies(e -> assertThat(e.getTargetUserId()).isEqualTo(customer.getId()))
                .satisfies(e -> assertThat(e.getDetails()).isEqualTo("role=ORGANIZER"))
                .satisfies(e -> assertThat(e.getClientIp()).isEqualTo(CLIENT_IP));
        assertThat(only(AuditEventType.ROLE_REVOKED).getDetails()).isEqualTo("role=ORGANIZER");
        assertThat(only(AuditEventType.ACCOUNT_STATUS_CHANGED).getDetails()).isEqualTo("from=ACTIVE, to=DISABLED");
        assertThat(events.findAll())
                .filteredOn(e -> e.getType() == AuditEventType.ALL_SESSIONS_ENDED)
                .allSatisfy(e -> assertThat(e.getActorUserId()).isEqualTo(admin.getId()))
                .isNotEmpty();
    }

    @Test
    void refusedAdminActionsLeaveNoEvent() {
        assertThat(mvc.delete()
                        .uri("/api/v1/admin/users/" + customer.getId() + "/roles/CUSTOMER")
                        .header("Authorization", "Bearer " + adminToken))
                .as("last role")
                .hasStatus(409);

        assertThat(events.count()).isZero();
    }

    @Test
    void sessionEventsAndRefreshTokenReuseAreRecorded() {
        JsonNode tokens = login(customer.getEmail());
        String first = tokens.get("refreshToken").asString();
        assertThat(post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + first + "\"}"))
                .hasStatus(200);
        assertThat(post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + first + "\"}"))
                .hasStatus(401);

        AuditEvent reuse = only(AuditEventType.REFRESH_TOKEN_REUSE_DETECTED);
        assertThat(reuse.getTargetUserId()).isEqualTo(customer.getId());
        assertThat(reuse.getClientIp()).isEqualTo(CLIENT_IP);
        assertNoSensitiveData(customer.getEmail(), first);
    }

    @Test
    void passwordResetRequestsAreRecordedTheSameWayForUnknownEmails() {
        String unknown = "nobody-" + UUID.randomUUID() + "@example.com";
        assertThat(post("/api/v1/auth/password/forgot", "{\"email\":\"" + unknown + "\"}"))
                .hasStatus(202);

        AuditEvent request = only(AuditEventType.PASSWORD_RESET_REQUESTED);
        assertThat(request.getEmailHash()).isEqualTo(emailHasher.hash(unknown));
        assertThat(request.getTargetUserId()).isNull();
        assertNoSensitiveData(unknown);
    }

    @Test
    void eventsCannotBeChanged() {
        login(customer.getEmail());

        assertThatThrownBy(() -> jdbc.update("UPDATE audit_events SET details = 'tampered'"))
                .hasMessageContaining("append-only");
    }

    @Test
    void recentEventsCannotBeDeletedOrTruncated() {
        login(customer.getEmail());

        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_events")).hasMessageContaining("cannot be deleted");
        assertThatThrownBy(() -> jdbc.execute("TRUNCATE audit_events")).hasMessageContaining("cannot be truncated");
        assertThat(events.count()).isEqualTo(1);
    }

    @Test
    void retentionDeletesOnlyOldEvents() {
        login(customer.getEmail());
        jdbc.update(
                "INSERT INTO audit_events (id, occurred_at, event_type) VALUES (?, ?, 'LOGIN_SUCCEEDED')",
                UUID.randomUUID(),
                Timestamp.from(Instant.now().minus(Duration.ofDays(400))));
        for (int i = 0; i < AuditRetention.BATCH_SIZE; i++) {
            jdbc.update(
                    "INSERT INTO audit_events (id, occurred_at, event_type) VALUES (?, ?, 'LOGIN_FAILED')",
                    UUID.randomUUID(),
                    Timestamp.from(Instant.now().minus(Duration.ofDays(366))));
        }

        assertThat(retention.deleteExpiredEvents()).as("more than one batch").isEqualTo(AuditRetention.BATCH_SIZE + 1);
        assertThat(events.findAll())
                .singleElement()
                .extracting(AuditEvent::getType)
                .isEqualTo(AuditEventType.LOGIN_SUCCEEDED);
    }

    @Test
    void onlyAdminsCanSearchTheAuditLog() {
        login(customer.getEmail());
        loginResult(customer.getEmail(), "wrong-password-value-2");
        String customerToken = login(customer.getEmail()).get("accessToken").asString();

        assertThat(mvc.get().uri("/api/v1/admin/audit-events")).hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/admin/audit-events").header("Authorization", "Bearer " + customerToken))
                .hasStatus(403);

        JsonNode byUser = search("?userId=" + customer.getId() + "&type=LOGIN_SUCCEEDED");
        assertThat(byUser.get("totalItems").asLong()).isEqualTo(2);
        assertThat(byUser.get("items").get(0).get("clientIp").asString()).isEqualTo(CLIENT_IP);

        JsonNode byEmail = search("?email=" + customer.getEmail().toUpperCase());
        assertThat(byEmail.get("totalItems").asLong()).isEqualTo(1);
        assertThat(byEmail.get("items").get(0).get("details").asString()).isEqualTo("reason=BAD_CREDENTIALS");
        assertThat(byEmail.toString()).doesNotContain(customer.getEmail());

        assertThat(search("?from=" + Instant.now().plusSeconds(60))
                        .get("totalItems")
                        .asLong())
                .isZero();
        assertThat(mvc.get().uri("/api/v1/admin/audit-events?size=201").header("Authorization", "Bearer " + adminToken))
                .hasStatus(400);
        assertThat(mvc.get()
                        .uri("/api/v1/admin/audit-events?type=NOT_A_TYPE")
                        .header("Authorization", "Bearer " + adminToken))
                .hasStatus(400);
    }

    private JsonNode search(String query) {
        MvcTestResult result = mvc.get()
                .uri("/api/v1/admin/audit-events" + query)
                .header("Authorization", "Bearer " + adminToken)
                .exchange();
        assertThat(result).hasStatus(200);
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    /** No column of any stored event holds an e-mail, a password or a token. */
    private void assertNoSensitiveData(String... values) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM audit_events");
        assertThat(rows).isNotEmpty();
        String all = rows.toString().toLowerCase();
        assertThat(all).doesNotContain(PASSWORD.toLowerCase()).doesNotContain("@");
        for (String value : values) {
            assertThat(all).doesNotContain(value.toLowerCase());
        }
    }

    private AuditEvent only(AuditEventType type) {
        List<AuditEvent> matching =
                events.findAll().stream().filter(e -> e.getType() == type).toList();
        assertThat(matching).as(type.name()).hasSize(1);
        return matching.getFirst();
    }

    private User save(String email, String hash, Role... extraRoles) {
        User user = User.register(email, hash);
        user.changeStatus(UserStatus.ACTIVE);
        for (Role role : extraRoles) {
            user.grantRole(role);
        }
        return users.saveAndFlush(user);
    }

    private MvcTestResult adminPut(String uri) {
        return mvc.put()
                .uri(uri)
                .header("Authorization", "Bearer " + adminToken)
                .with(clientIp())
                .exchange();
    }

    private JsonNode login(String email) {
        MvcTestResult result = loginResult(email, PASSWORD);
        assertThat(result).hasStatus(200);
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private MvcTestResult loginResult(String email, String password) {
        return post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(clientIp())
                .exchange();
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor clientIp() {
        return request -> {
            request.setRemoteAddr(CLIENT_IP);
            return request;
        };
    }
}
