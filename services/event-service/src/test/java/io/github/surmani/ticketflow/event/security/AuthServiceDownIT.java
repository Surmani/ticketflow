package io.github.surmani.ticketflow.event.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.event.support.PostgresTestcontainer;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The auth-service's JWKS accepts connections but never answers (hung or overloaded): the event-service still starts,
 * serves the public catalog, and answers token requests quickly with 503 and Retry-After, not 401 (the token may be
 * valid, and the client must not drop its session) and not 500.
 */
@SpringBootTest(properties = "event.jwt.jwks-timeout=500ms")
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
class AuthServiceDownIT {

    /** Accepts TCP connections (backlog) but never reads or answers them. */
    private static final ServerSocket HUNG_SERVER = hungServer();

    @Autowired
    private MockMvcTester mvc;

    @DynamicPropertySource
    static void jwt(DynamicPropertyRegistry registry) {
        registry.add(
                "event.jwt.jwk-set-uri",
                () -> "http://localhost:" + HUNG_SERVER.getLocalPort() + "/.well-known/jwks.json");
        registry.add("event.jwt.issuer", () -> TestAuthServer.ISSUER);
    }

    @AfterAll
    static void stop() throws IOException {
        HUNG_SERVER.close();
    }

    @Test
    void publicCatalogWorksAndTokenChecksFailFastWith503() {
        assertThat(mvc.get().uri("/api/v1/events")).hasStatus(200);

        Instant start = Instant.now();
        String token = TestAuthServer.sign(
                TestAuthServer.newKey(),
                TestAuthServer.validClaims()
                        .claim("roles", java.util.List.of("ADMIN"))
                        .build());
        assertThat(mvc.get().uri("/api/v1/admin/events").header("Authorization", "Bearer " + token))
                .hasStatus(503)
                .hasHeader("Retry-After", "5")
                .bodyJson()
                .isLenientlyEqualTo("{\"title\":\"Service unavailable\",\"status\":503}");
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(5));
    }

    private static ServerSocket hungServer() {
        try {
            return new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
