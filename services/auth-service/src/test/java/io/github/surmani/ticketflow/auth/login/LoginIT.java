package io.github.surmani.ticketflow.auth.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

import io.github.surmani.ticketflow.auth.jwt.JwtProperties;
import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

/** Login, access token and protected endpoint, end to end with a real PostgreSQL. */
@AuthServiceIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class LoginIT {

    private static final String EMAIL = "lucas@example.com";
    private static final String PASSWORD = "violet-tram-orbit-77";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @MockitoSpyBean
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void cleanDatabase() {
        users.deleteAll();
    }

    @Test
    void activeUserLogsInAndReadsOwnAccount(CapturedOutput output) {
        User user = createUser(UserStatus.ACTIVE);

        MvcTestResult login = login(EMAIL, PASSWORD);

        assertThat(login)
                .hasStatus(200)
                .hasHeader("Cache-Control", "no-store")
                .bodyJson()
                .isLenientlyEqualTo("{\"tokenType\":\"Bearer\",\"expiresIn\":900}");
        String token = accessToken(login);

        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .hasStatus(200)
                .bodyJson()
                .isStrictlyEqualTo("{\"id\":\"" + user.getId() + "\",\"email\":\"" + EMAIL
                        + "\",\"status\":\"ACTIVE\",\"roles\":[\"CUSTOMER\"]}");
        assertThat(output.getAll())
                .doesNotContain(PASSWORD)
                .doesNotContain(token)
                .doesNotContain(EMAIL);
    }

    @Test
    void emailIsCaseInsensitive() {
        createUser(UserStatus.ACTIVE);

        assertThat(login("  LUCAS@Example.com ", PASSWORD)).hasStatus(200);
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() {
        createUser(UserStatus.ACTIVE);

        MvcTestResult wrongPassword = login(EMAIL, "violet-tram-orbit-78");
        MvcTestResult unknownEmail = login("nobody@example.com", PASSWORD);

        assertThat(wrongPassword).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(unknownEmail).hasStatus(401);
        assertThat(wrongPassword.getResponse().getContentAsByteArray())
                .isEqualTo(unknownEmail.getResponse().getContentAsByteArray());
    }

    @Test
    void unknownEmailStillRunsAPasswordHashCheck() {
        // Without this, "unknown e-mail" would answer much faster than "wrong password" and reveal which e-mails exist.
        clearInvocations(passwordEncoder);

        assertThat(login("nobody@example.com", PASSWORD)).hasStatus(401);

        verify(passwordEncoder, atLeastOnce()).matches(eq(PASSWORD), anyString());
    }

    @Test
    void unverifiedAccountIsToldOnlyWithTheRightPassword() {
        createUser(UserStatus.PENDING_VERIFICATION);

        assertThat(login(EMAIL, PASSWORD))
                .hasStatus(403)
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Account not active\"}");
        // Without the password, nothing tells that the account exists or is unverified.
        assertThat(login(EMAIL, "violet-tram-orbit-78")).hasStatus(401);
    }

    @Test
    void lockedAccountIsToldOnlyWithTheRightPassword() {
        createUser(UserStatus.LOCKED);

        assertThat(login(EMAIL, PASSWORD))
                .hasStatus(403)
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Account locked\"}");
        assertThat(login(EMAIL, "violet-tram-orbit-78")).hasStatus(401);
    }

    @Test
    void protectedEndpointRejectsMissingOrInvalidTokens() {
        createUser(UserStatus.ACTIVE);
        String token = accessToken(login(EMAIL, PASSWORD));
        String tampered = token.substring(0, token.length() - 4) + (token.endsWith("AAAA") ? "BBBB" : "AAAA");

        assertThat(mvc.get().uri("/api/v1/users/me")).hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Bearer " + tampered))
                .hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Bearer not-a-jwt"))
                .hasStatus(401);
    }

    @Test
    void tokenStopsWorkingOnMeWhenTheAccountIsLocked() {
        User user = createUser(UserStatus.ACTIVE);
        String token = accessToken(login(EMAIL, PASSWORD));

        user.changeStatus(UserStatus.LOCKED);
        users.saveAndFlush(user);

        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .hasStatus(403);
    }

    @Test
    void tokenOfADeletedUserIsRejectedOnMe() {
        createUser(UserStatus.ACTIVE);
        String token = accessToken(login(EMAIL, PASSWORD));
        users.deleteAll();

        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .hasStatus(401);
    }

    @Test
    void validlySignedTokenWithANonUuidSubjectIsRejectedOnMe() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .audience(List.of(jwtProperties.audience()))
                .subject("not-a-uuid")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .build();
        String token = jwtEncoder
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();

        assertThat(mvc.get().uri("/api/v1/users/me").header("Authorization", "Bearer " + token))
                .hasStatus(401);
    }

    @Test
    void jwksPublishesOnlyThePublicKey() {
        MvcTestResult jwks = mvc.get().uri("/.well-known/jwks.json").exchange();

        assertThat(jwks)
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("{\"keys\":[{\"kty\":\"RSA\",\"use\":\"sig\",\"alg\":\"RS256\",\"e\":\"AQAB\"}]}");
        assertThat(jwks)
                .bodyText()
                .doesNotContain("\"d\"")
                .doesNotContain("\"p\"")
                .doesNotContain("\"q\"")
                .doesNotContain("\"dp\"");
    }

    @Test
    void invalidBodyIsRejectedWithoutEchoingThePassword() {
        assertThat(login("", "x".repeat(600))).hasStatus(400).bodyText().doesNotContain("xxxxxxxx");
    }

    private User createUser(UserStatus status) {
        User user = User.register(EMAIL, passwordEncoder.encode(PASSWORD));
        user.changeStatus(status);
        return users.saveAndFlush(user);
    }

    private MvcTestResult login(String email, String password) {
        return mvc.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .exchange();
    }

    private String accessToken(MvcTestResult login) {
        return json.readTree(login.getResponse().getContentAsByteArray())
                .get("accessToken")
                .asString();
    }
}
