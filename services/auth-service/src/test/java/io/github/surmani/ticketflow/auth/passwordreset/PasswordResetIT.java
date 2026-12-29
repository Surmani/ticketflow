package io.github.surmani.ticketflow.auth.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.support.Mailpit;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** "Forgot password" and reset, end to end with PostgreSQL and a real SMTP server (Mailpit). */
@AuthServiceIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class PasswordResetIT {

    private static final String EMAIL = "lucas@example.com";
    private static final String OLD_PASSWORD = "violet-tram-orbit-77";
    private static final String NEW_PASSWORD = "amber kite harbor forty two";
    private static final Pattern TOKEN = Pattern.compile("reset-password#token=([A-Za-z0-9_-]{43})");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Mailpit mailpit;

    @Autowired
    private PasswordResetService passwordResetService;

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void cleanDatabaseAndMailbox() {
        users.deleteAll();
        mailpit.clear();
    }

    @Test
    void resetSetsTheNewPasswordEndsEverySessionAndNotifiesTheOwner(CapturedOutput output) {
        createUser(UserStatus.ACTIVE);
        String refreshToken = login(OLD_PASSWORD).get("refreshToken").asString();

        String token = requestResetLink();
        assertThat(reset(token, NEW_PASSWORD)).hasStatus(204);

        assertThat(loginResult(OLD_PASSWORD)).hasStatus(401);
        assertThat(loginResult(NEW_PASSWORD)).hasStatus(200);
        assertThat(post("/api/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}"))
                .as("sessions from before the reset are ended")
                .hasStatus(401);
        await().untilAsserted(() -> assertThat(mailpit.messagesTo(EMAIL))
                .extracting(Mailpit.Message::subject)
                .contains("Your TicketFlow password was changed"));
        assertThat(output.getAll())
                .doesNotContain(token)
                .doesNotContain(NEW_PASSWORD)
                .doesNotContain(EMAIL);
    }

    @Test
    void sameAnswerWhetherOrNotTheEmailHasAnActiveAccount() {
        createUser(UserStatus.ACTIVE);
        users.saveAndFlush(pending("pending@example.com"));

        MvcTestResult known = forgot(EMAIL);
        MvcTestResult unknown = forgot("nobody@example.com");
        MvcTestResult notActive = forgot("pending@example.com");

        assertThat(known).hasStatus(202);
        assertThat(unknown).hasStatus(202);
        assertThat(notActive).hasStatus(202);
        assertThat(known.getResponse().getContentAsByteArray())
                .isEqualTo(unknown.getResponse().getContentAsByteArray())
                .isEqualTo(notActive.getResponse().getContentAsByteArray());
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            assertThat(mailpit.messagesTo(EMAIL)).hasSize(1);
            assertThat(mailpit.messagesTo("nobody@example.com")).isEmpty();
            assertThat(mailpit.messagesTo("pending@example.com")).isEmpty();
        });
    }

    @Test
    void linkWorksOnlyOnce() {
        createUser(UserStatus.ACTIVE);
        String token = requestResetLink();

        assertThat(reset(token, NEW_PASSWORD)).hasStatus(204);
        assertThat(reset(token, NEW_PASSWORD + " again"))
                .hasStatus(400)
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Invalid reset link\"}");
        assertThat(loginResult(NEW_PASSWORD)).hasStatus(200);
    }

    @Test
    void newLinkInvalidatesThePreviousOne() {
        createUser(UserStatus.ACTIVE);
        String first = requestResetLink();
        forgot(EMAIL);
        await().untilAsserted(() -> assertThat(mailpit.messagesTo(EMAIL)).hasSize(2));
        String second = tokenFrom(mailpit.messagesTo(EMAIL).get(1).text());

        assertThat(reset(first, NEW_PASSWORD)).hasStatus(400);
        assertThat(reset(second, NEW_PASSWORD)).hasStatus(204);
    }

    @Test
    void linkExpiresAfter30Minutes() {
        createUser(UserStatus.ACTIVE);
        String token = requestResetLink();
        assertThat(jdbc.queryForObject(
                        "select extract(epoch from expires_at - created_at) from password_reset_tokens", Double.class))
                .isEqualTo(30 * 60.0);

        jdbc.update("update password_reset_tokens set expires_at = now() - interval '1 second'");

        assertThat(reset(token, NEW_PASSWORD)).hasStatus(400);
        assertThat(loginResult(OLD_PASSWORD)).hasStatus(200);
    }

    @Test
    void lockedAccountCannotBeReopenedWithAResetLink() {
        User user = createUser(UserStatus.ACTIVE);
        String token = requestResetLink();
        user.changeStatus(UserStatus.LOCKED);
        users.saveAndFlush(user);

        assertThat(reset(token, NEW_PASSWORD)).hasStatus(400);
    }

    @Test
    void weakNewPasswordIsRejectedAndTheLinkStillWorks() {
        createUser(UserStatus.ACTIVE);
        String token = requestResetLink();

        assertThat(reset(token, "password1234"))
                .hasStatus(400)
                .bodyText()
                .contains("newPassword")
                .doesNotContain("password1234");
        assertThat(reset(token, NEW_PASSWORD)).hasStatus(204);
    }

    @Test
    void invalidTokensGetTheSameAnswer() {
        MvcTestResult unknown = reset("A".repeat(43), NEW_PASSWORD);
        MvcTestResult malformed = reset("not-a-token", NEW_PASSWORD);

        assertThat(unknown).hasStatus(400);
        assertThat(malformed).hasStatus(400);
        assertThat(unknown.getResponse().getContentAsByteArray())
                .isEqualTo(malformed.getResponse().getContentAsByteArray());
    }

    @Test
    void storesOnlyTheTokenHash() {
        createUser(UserStatus.ACTIVE);
        String token = requestResetLink();

        assertThat(jdbc.queryForList("select token_hash from password_reset_tokens", String.class))
                .hasSize(1)
                .doesNotContain(token)
                .allMatch(hash -> hash.matches("[0-9a-f]{64}"));
    }

    @Test
    void concurrentResetsWithTheSameLinkSucceedOnce() throws Exception {
        createUser(UserStatus.ACTIVE);
        String token = requestResetLink();

        List<Boolean> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            List<Future<Boolean>> calls = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String password = NEW_PASSWORD + i;
                calls.add(executor.submit(() -> {
                    try {
                        passwordResetService.resetPassword(token, password);
                        return true;
                    } catch (InvalidPasswordResetTokenException e) {
                        return false;
                    }
                }));
            }
            for (Future<Boolean> call : calls) {
                results.add(call.get(30, TimeUnit.SECONDS));
            }
        }

        assertThat(results).containsOnlyOnce(true);
    }

    private User createUser(UserStatus status) {
        User user = User.register(EMAIL, passwordEncoder.encode(OLD_PASSWORD));
        user.changeStatus(status);
        return users.saveAndFlush(user);
    }

    private User pending(String email) {
        return User.register(email, passwordEncoder.encode(OLD_PASSWORD));
    }

    private String requestResetLink() {
        assertThat(forgot(EMAIL)).hasStatus(202);
        await().untilAsserted(() -> assertThat(mailpit.messagesTo(EMAIL)).hasSize(1));
        Mailpit.Message message = mailpit.messagesTo(EMAIL).getFirst();
        assertThat(message.subject()).isEqualTo("Reset your TicketFlow password");
        assertThat(message.text()).contains("expires in 30 minutes");
        return tokenFrom(message.text());
    }

    private static String tokenFrom(String text) {
        Matcher matcher = TOKEN.matcher(text);
        assertThat(matcher.find()).as("reset link in the e-mail").isTrue();
        return matcher.group(1);
    }

    private MvcTestResult forgot(String email) {
        return post("/api/v1/auth/password/forgot", "{\"email\":\"" + email + "\"}");
    }

    private MvcTestResult reset(String token, String newPassword) {
        return post(
                "/api/v1/auth/password/reset", "{\"token\":\"" + token + "\",\"newPassword\":\"" + newPassword + "\"}");
    }

    private MvcTestResult loginResult(String password) {
        return post("/api/v1/auth/login", "{\"email\":\"" + EMAIL + "\",\"password\":\"" + password + "\"}");
    }

    private JsonNode login(String password) {
        MvcTestResult result = loginResult(password);
        assertThat(result).hasStatus(200);
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private MvcTestResult post(String uri, String body) {
        return mvc.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
