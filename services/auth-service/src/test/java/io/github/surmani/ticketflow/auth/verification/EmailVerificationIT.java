package io.github.surmani.ticketflow.auth.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.github.surmani.ticketflow.auth.security.OpaqueTokens;
import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.support.Mailpit;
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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Registration, verification e-mail and account activation, end to end with PostgreSQL and Mailpit. */
@AuthServiceIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class EmailVerificationIT {

    private static final String EMAIL = "lucas@example.com";
    private static final Pattern LINK = Pattern.compile("http://localhost:4200/verify-email#token=([A-Za-z0-9_-]{43})");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Mailpit mailpit;

    @Autowired
    private EmailVerificationService verificationService;

    @BeforeEach
    void cleanDatabaseAndMailbox() {
        users.deleteAll();
        mailpit.clear();
    }

    @Test
    void verificationLinkActivatesTheAccountOnce(CapturedOutput output) {
        String token = registerAndReadToken();

        assertThat(verify(token)).hasStatus(204);
        assertThat(users.findByEmail(EMAIL).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);

        // Single use
        assertThat(verify(token)).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(output.getAll()).doesNotContain(token);
    }

    @Test
    void storesOnlyTheTokenHash() {
        String token = registerAndReadToken();

        List<String> stored = jdbc.queryForList("select token_hash from email_verification_tokens", String.class);
        assertThat(stored).containsExactly(OpaqueTokens.hash(token)).doesNotContain(token);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = registerAndReadToken();
        jdbc.update("update email_verification_tokens set expires_at = now() - interval '1 minute'");

        assertThat(verify(token))
                .hasStatus(400)
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Invalid verification link\"}");
        assertThat(users.findByEmail(EMAIL).orElseThrow().getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
    }

    @Test
    void tokenExpiresAfter24Hours() {
        registerAndReadToken();

        Double hours = jdbc.queryForObject(
                "select extract(epoch from expires_at - created_at) / 3600 from email_verification_tokens",
                Double.class);
        assertThat(hours).isEqualTo(24.0);
    }

    @Test
    void unknownAndMalformedTokensGetTheSameAnswer() {
        MvcTestResult unknown = verify(OpaqueTokens.generate());
        MvcTestResult malformed = verify("not-a-token");

        assertThat(unknown).hasStatus(400);
        assertThat(malformed).hasStatus(400);
        assertThat(unknown.getResponse().getContentAsByteArray())
                .isEqualTo(malformed.getResponse().getContentAsByteArray());
    }

    @Test
    void lockedAccountIsNotActivatedByAnOldLink() {
        String token = registerAndReadToken();
        jdbc.update("update users set status = 'LOCKED'");

        assertThat(verify(token)).hasStatus(400);
        assertThat(users.findByEmail(EMAIL).orElseThrow().getStatus()).isEqualTo(UserStatus.LOCKED);
    }

    @Test
    void resendIssuesANewLinkAndInvalidatesTheOldOne() {
        String first = registerAndReadToken();

        assertThat(resend(EMAIL)).hasStatus(202);
        await().untilAsserted(() -> assertThat(mailpit.messagesTo(EMAIL)).hasSize(2));
        String second = tokenFrom(mailpit.messagesTo(EMAIL).get(1));

        assertThat(second).isNotEqualTo(first);
        assertThat(verify(first)).hasStatus(400);
        assertThat(verify(second)).hasStatus(204);
    }

    @Test
    void resendDoesNotRevealWhichEmailsExist() {
        registerAndReadToken();
        assertThat(verify(tokenFrom(mailpit.messagesTo(EMAIL).getFirst()))).hasStatus(204);

        MvcTestResult active = resend(EMAIL);
        MvcTestResult unknown = resend("nobody@example.com");

        assertThat(active).hasStatus(202);
        assertThat(unknown).hasStatus(202);
        assertThat(active.getResponse().getContentAsByteArray())
                .isEqualTo(unknown.getResponse().getContentAsByteArray());
        // Resends run in the background: make sure no e-mail shows up for a while.
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            assertThat(mailpit.messagesTo("nobody@example.com")).isEmpty();
            assertThat(mailpit.messagesTo(EMAIL)).hasSize(1);
        });
    }

    @Test
    void concurrentResendsLeaveOnlyOneValidToken() throws Exception {
        registerAndReadToken();

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<?>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(executor.submit(() -> verificationService.resendNow(EMAIL)));
            }
            for (Future<?> call : calls) {
                call.get(10, TimeUnit.SECONDS);
            }
        }

        Integer valid = jdbc.queryForObject(
                "select count(*) from email_verification_tokens where used_at is null", Integer.class);
        assertThat(valid).isEqualTo(1);
    }

    private String registerAndReadToken() {
        assertThat(mvc.post()
                        .uri("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"violet-tram-orbit-77\"}"))
                .hasStatus(202);
        await().untilAsserted(() -> assertThat(mailpit.messagesTo(EMAIL)).hasSize(1));
        return tokenFrom(mailpit.messagesTo(EMAIL).getFirst());
    }

    private static String tokenFrom(Mailpit.Message mail) {
        Matcher matcher = LINK.matcher(mail.text());
        assertThat(matcher.find()).as("verification link in the e-mail").isTrue();
        return matcher.group(1);
    }

    private MvcTestResult verify(String token) {
        return mvc.post()
                .uri("/api/v1/auth/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}")
                .exchange();
    }

    private MvcTestResult resend(String email) {
        return mvc.post()
                .uri("/api/v1/auth/verify-email/resend")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}")
                .exchange();
    }
}
