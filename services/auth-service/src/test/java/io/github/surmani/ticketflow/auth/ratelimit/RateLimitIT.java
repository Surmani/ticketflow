package io.github.surmani.ticketflow.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Rate limits and the login lockout against a real Redis, with small limits. */
@AuthServiceIntegrationTest
@TestPropertySource(
        properties = {
            "auth.rate-limit.login-per-ip.requests=8",
            "auth.rate-limit.login-per-account.requests=6",
            "auth.rate-limit.register-per-ip.requests=2",
            "auth.rate-limit.resend-per-ip.requests=10",
            "auth.rate-limit.resend-per-account.requests=2",
            "auth.rate-limit.password-reset-per-account.requests=2",
            "auth.rate-limit.token-per-ip.requests=3",
            "auth.rate-limit.lockout.max-failures=3"
        })
class RateLimitIT {

    private static final String EMAIL = "lucas@example.com";
    private static final String PASSWORD = "violet-tram-orbit-77";
    private static final String WRONG = "violet-tram-orbit-78";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private StringRedisTemplate redis;

    private int nextIp = 1;

    @BeforeEach
    void reset() {
        users.deleteAll();
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
        User user = User.register(EMAIL, passwordEncoder.encode(PASSWORD));
        user.changeStatus(UserStatus.ACTIVE);
        users.saveAndFlush(user);
    }

    @Test
    void lockoutAfterRepeatedFailuresBlocksEvenTheRightPassword() {
        for (int i = 0; i < 3; i++) {
            assertThat(login(EMAIL, WRONG, freshIp())).hasStatus(401);
        }

        MvcTestResult locked = login(EMAIL, PASSWORD, freshIp());

        assertThat(locked).hasStatus(429).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        long retryAfter = Long.parseLong(locked.getResponse().getHeader("Retry-After"));
        assertThat(retryAfter).isBetween(1L, 15 * 60L);
    }

    @Test
    void lockoutLooksTheSameForAnUnknownEmail() {
        for (int i = 0; i < 3; i++) {
            login(EMAIL, WRONG, freshIp());
            login("nobody@example.com", WRONG, freshIp());
        }

        MvcTestResult known = login(EMAIL, WRONG, freshIp());
        MvcTestResult unknown = login("nobody@example.com", WRONG, freshIp());

        assertThat(known).hasStatus(429);
        assertThat(unknown).hasStatus(429);
        assertThat(known.getResponse().getContentAsByteArray())
                .isEqualTo(unknown.getResponse().getContentAsByteArray());
    }

    @Test
    void successfulLoginResetsTheFailureCount() {
        login(EMAIL, WRONG, freshIp());
        login(EMAIL, WRONG, freshIp());
        assertThat(login(EMAIL, PASSWORD, freshIp())).hasStatus(200);

        login(EMAIL, WRONG, freshIp());
        login(EMAIL, WRONG, freshIp());
        assertThat(login(EMAIL, PASSWORD, freshIp())).hasStatus(200);
    }

    @Test
    void loginIsLimitedPerIpAcrossEmails() {
        String ip = "198.51.100.20";
        for (int i = 0; i < 8; i++) {
            assertThat(login("user" + i + "@example.com", WRONG, ip)).hasStatus(401);
        }

        assertThat(login("user9@example.com", WRONG, ip)).hasStatus(429).containsHeader("Retry-After");
        assertThat(login(EMAIL, PASSWORD, freshIp()))
                .as("other IPs are not affected")
                .hasStatus(200);
    }

    @Test
    void loginIsLimitedPerAccountAcrossIps() {
        for (int i = 0; i < 6; i++) {
            assertThat(login(EMAIL, PASSWORD, freshIp())).hasStatus(200);
        }

        assertThat(login(EMAIL, PASSWORD, freshIp())).hasStatus(429);
        assertThat(login("  LUCAS@example.COM", PASSWORD, freshIp()))
                .as("same account, other spelling")
                .hasStatus(429);
    }

    @Test
    void registrationIsLimitedPerIp() {
        String ip = "198.51.100.30";
        assertThat(register("a1@example.com", ip)).hasStatus(202);
        assertThat(register("a2@example.com", ip)).hasStatus(202);

        assertThat(register("a3@example.com", ip)).hasStatus(429);
    }

    @Test
    void resendIsLimitedPerEmailWhetherOrNotItExists() {
        for (String email : Set.of(EMAIL, "nobody@example.com")) {
            assertThat(resend(email, freshIp())).hasStatus(202);
            assertThat(resend(email, freshIp())).hasStatus(202);
            assertThat(resend(email, freshIp())).hasStatus(429);
        }
    }

    @Test
    void forgotPasswordIsLimitedPerEmailWhetherOrNotItExists() {
        for (String email : Set.of(EMAIL, "nobody@example.com")) {
            String body = "{\"email\":\"" + email + "\"}";
            assertThat(post("/api/v1/auth/password/forgot", body, freshIp())).hasStatus(202);
            assertThat(post("/api/v1/auth/password/forgot", body, freshIp())).hasStatus(202);
            assertThat(post("/api/v1/auth/password/forgot", body, freshIp())).hasStatus(429);
        }
    }

    @Test
    void tokenEndpointsAreLimitedPerIp() {
        String ip = "198.51.100.40";
        String body = "{\"refreshToken\":\"" + "A".repeat(43) + "\"}";
        assertThat(post("/api/v1/auth/refresh", body, ip)).hasStatus(401);
        assertThat(post("/api/v1/auth/logout", body, ip)).hasStatus(204);
        assertThat(post("/api/v1/auth/verify-email", "{\"token\":\"" + "A".repeat(43) + "\"}", ip))
                .hasStatus(400);

        assertThat(post("/api/v1/auth/refresh", body, ip)).hasStatus(429);
    }

    @Test
    void ipv6ClientsAreLimitedPerSlash64() {
        for (int i = 0; i < 8; i++) {
            login("user" + i + "@example.com", WRONG, "2001:db8:aa:bb::" + Integer.toHexString(i + 1));
        }

        assertThat(login("user9@example.com", WRONG, "2001:db8:aa:bb:ffff::1")).hasStatus(429);
    }

    @Test
    void redisNeverHoldsEmailsOrIps() {
        login(EMAIL, WRONG, "198.51.100.50");

        assertThat(redis.keys("*")).isNotEmpty().noneMatch(key -> key.contains("lucas") || key.contains("198.51"));
    }

    private String freshIp() {
        return "203.0.113." + nextIp++;
    }

    private MvcTestResult login(String email, String password, String ip) {
        return post("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", ip);
    }

    private MvcTestResult register(String email, String ip) {
        return post("/api/v1/auth/register", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}", ip);
    }

    private MvcTestResult resend(String email, String ip) {
        return post("/api/v1/auth/verify-email/resend", "{\"email\":\"" + email + "\"}", ip);
    }

    private MvcTestResult post(String uri, String body, String ip) {
        return mvc.post()
                .uri(uri)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
