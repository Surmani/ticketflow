package io.github.surmani.ticketflow.auth.registration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** End-to-end registration against a real PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
@ExtendWith(OutputCaptureExtension.class)
class RegistrationIT {

    private static final String PASSWORD = "violet-tram-orbit-77";
    private static final String ACCEPTED_BODY =
            "{\"message\":\"If this e-mail can be used, a verification link will be sent to it.\"}";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        users.deleteAll();
    }

    @Test
    void registersPendingCustomerWithArgon2idHash(CapturedOutput output) {
        MvcTestResult result = register("Lucas@Example.com", PASSWORD);

        assertThat(result).hasStatus(202).bodyJson().isStrictlyEqualTo(ACCEPTED_BODY);
        User user = users.findByEmail("lucas@example.com").orElseThrow();
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
        assertThat(user.getPasswordHash()).startsWith("{argon2id}$argon2id$").doesNotContain(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(output.getAll()).doesNotContain(PASSWORD).doesNotContain("lucas@example.com");
    }

    @Test
    void existingEmailGetsTheSameResponseAndNoSecondAccount() {
        register("lucas@example.com", PASSWORD);
        String firstHash = users.findByEmail("lucas@example.com").orElseThrow().getPasswordHash();

        MvcTestResult again = register("LUCAS@example.com", "another-uncommon-pass-42");

        assertThat(again).hasStatus(202).bodyJson().isStrictlyEqualTo(ACCEPTED_BODY);
        assertThat(users.count()).isEqualTo(1);
        assertThat(users.findByEmail("lucas@example.com").orElseThrow().getPasswordHash())
                .isEqualTo(firstHash);
    }

    @Test
    void invalidFieldsReturnProblemDetailWithoutEchoingValues() {
        MvcTestResult result = register("not-an-email", "password1234");

        assertThat(result)
                .hasStatus(400)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"status":400,"title":"Invalid request","detail":"The request has invalid fields.",
                         "errors":[{"field":"email"},
                                   {"field":"password","message":"is too common or has appeared in a data breach"}]}
                        """);
        assertThat(result).bodyText().doesNotContain("password1234").doesNotContain("not-an-email");
        assertThat(users.count()).isZero();
    }

    @Test
    void shortPasswordIsRejected() {
        assertThat(register("lucas@example.com", "Sh0rt!pass"))
                .hasStatus(400)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"errors":[{"field":"password","message":"must have at least 12 characters"}]}""");
    }

    @Test
    void malformedJsonReturnsProblemDetail() {
        assertThat(mvc.post()
                        .uri("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":"))
                .hasStatus(400)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void otherEndpointsRequireAuthentication() {
        assertThat(mvc.get().uri("/api/v1/users")).hasStatus(403);
        assertThat(mvc.get().uri("/api/v1/auth/register")).hasStatus(403);
    }

    @Test
    void noGeneratedDefaultPasswordIsLogged(CapturedOutput output) {
        assertThat(output.getAll()).doesNotContain("generated security password");
    }

    private MvcTestResult register(String email, String password) {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        return mvc.post()
                .uri("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
