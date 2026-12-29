package io.github.surmani.ticketflow.auth.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.security.OpaqueTokens;
import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

/** Refresh token rotation, reuse detection and logout, end to end with a real PostgreSQL. */
@AuthServiceIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class SessionIT {

    private static final String EMAIL = "lucas@example.com";
    private static final String PASSWORD = "violet-tram-orbit-77";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RefreshTokenService refreshTokens;

    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void createActiveUser() {
        users.deleteAll();
        User user = User.register(EMAIL, passwordEncoder.encode(PASSWORD));
        user.changeStatus(UserStatus.ACTIVE);
        users.saveAndFlush(user);
    }

    @Test
    void loginReturnsARefreshTokenValidFor7Days() {
        JsonNode tokens = login();

        assertThat(tokens.get("refreshToken").asString()).matches("[A-Za-z0-9_-]{43}");
        assertThat(tokens.get("refreshExpiresIn").asLong()).isEqualTo(7 * 24 * 3600);
    }

    @Test
    void refreshRotatesTheTokenAndReturnsAWorkingAccessToken(CapturedOutput output) {
        String first = login().get("refreshToken").asString();

        MvcTestResult refreshed = refresh(first);

        assertThat(refreshed).hasStatus(200).hasHeader("Cache-Control", "no-store");
        JsonNode tokens = body(refreshed);
        String second = tokens.get("refreshToken").asString();
        assertThat(second).isNotEqualTo(first);
        assertThat(mvc.get()
                        .uri("/api/v1/users/me")
                        .header(
                                "Authorization",
                                "Bearer " + tokens.get("accessToken").asString()))
                .hasStatus(200);
        assertThat(refresh(second)).hasStatus(200);
        assertThat(output.getAll()).doesNotContain(first).doesNotContain(second);
    }

    @Test
    void reusingAReplacedTokenRevokesTheWholeSession() {
        String stolen = login().get("refreshToken").asString();
        String legitimate = body(refresh(stolen)).get("refreshToken").asString();

        // The attacker (or the client) presents the already replaced token again.
        assertThat(refresh(stolen)).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);

        // The whole family is revoked: the newest token no longer works either.
        assertThat(refresh(legitimate)).hasStatus(401);
    }

    @Test
    void reuseRevokesOnlyThatSession() {
        String otherDevice = login().get("refreshToken").asString();
        String stolen = login().get("refreshToken").asString();
        refresh(stolen);

        assertThat(refresh(stolen)).hasStatus(401);
        assertThat(refresh(otherDevice)).hasStatus(200);
    }

    @Test
    void concurrentRefreshesWithTheSameTokenSucceedAtMostOnce() throws Exception {
        String token = login().get("refreshToken").asString();

        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(6)) {
            List<Future<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                calls.add(executor.submit(() -> {
                    try {
                        refreshTokens.rotate(token);
                        return 200;
                    } catch (InvalidRefreshTokenException e) {
                        return 401;
                    }
                }));
            }
            for (Future<Integer> call : calls) {
                statuses.add(call.get(10, TimeUnit.SECONDS));
            }
        }

        assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 401);
        // The other attempts were reuse: the whole session is revoked.
        Integer active = jdbc.queryForObject(
                "select count(*) from refresh_tokens where revoked_at is null and replaced_at is null", Integer.class);
        assertThat(active).isZero();
    }

    @Test
    void storesOnlyTokenHashes() {
        String token = login().get("refreshToken").asString();

        List<String> stored = jdbc.queryForList("select token_hash from refresh_tokens", String.class);
        assertThat(stored).containsExactly(OpaqueTokens.hash(token)).doesNotContain(token);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = login().get("refreshToken").asString();
        jdbc.update("update refresh_tokens set expires_at = now() - interval '1 second'");

        assertThat(refresh(token)).hasStatus(401);
    }

    @Test
    void unknownAndMalformedTokensGetTheSameAnswer() {
        MvcTestResult unknown = refresh(OpaqueTokens.generate());
        MvcTestResult malformed = refresh("not-a-token");

        assertThat(unknown).hasStatus(401);
        assertThat(malformed).hasStatus(401);
        assertThat(unknown.getResponse().getContentAsByteArray())
                .isEqualTo(malformed.getResponse().getContentAsByteArray());
    }

    @Test
    void lockedAccountCannotRefresh() {
        String token = login().get("refreshToken").asString();
        jdbc.update("update users set status = 'LOCKED'");

        assertThat(refresh(token)).hasStatus(401);
        jdbc.update("update users set status = 'ACTIVE'");
        assertThat(refresh(token)).as("the session was revoked").hasStatus(401);
    }

    @Test
    void logoutEndsTheSession() {
        String token = login().get("refreshToken").asString();

        assertThat(logout(token)).hasStatus(204);
        assertThat(refresh(token)).hasStatus(401);
        assertThat(logout(token)).as("idempotent").hasStatus(204);
        assertThat(logout(OpaqueTokens.generate())).as("unknown token").hasStatus(204);
    }

    @Test
    void logoutAllEndsEverySessionAndRequiresAnAccessToken() {
        String laptop = login().get("refreshToken").asString();
        JsonNode phone = login();

        assertThat(mvc.post().uri("/api/v1/auth/logout-all")).hasStatus(401);
        assertThat(mvc.post()
                        .uri("/api/v1/auth/logout-all")
                        .header(
                                "Authorization",
                                "Bearer " + phone.get("accessToken").asString()))
                .hasStatus(204);

        assertThat(refresh(laptop)).hasStatus(401);
        assertThat(refresh(phone.get("refreshToken").asString())).hasStatus(401);
    }

    private JsonNode login() {
        MvcTestResult result = mvc.post()
                .uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}")
                .exchange();
        assertThat(result).hasStatus(200);
        return body(result);
    }

    private MvcTestResult refresh(String refreshToken) {
        return post("/api/v1/auth/refresh", refreshToken);
    }

    private MvcTestResult logout(String refreshToken) {
        return post("/api/v1/auth/logout", refreshToken);
    }

    private MvcTestResult post(String uri, String refreshToken) {
        return mvc.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}")
                .exchange();
    }

    private JsonNode body(MvcTestResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }
}
