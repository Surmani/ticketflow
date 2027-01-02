package io.github.surmani.ticketflow.event.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.common.security.ApiSecurityHeaders;
import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Shared HTTP protections are active on the event-service too: headers, CORS and the body size limit. */
@EventServiceIntegrationTest
class HardeningIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAuthServer authServer;

    @Test
    void responsesCarryStrictSecurityHeaders() {
        assertThat(mvc.get().uri("/api/v1/events"))
                .hasStatus(200)
                .hasHeader("Content-Security-Policy", ApiSecurityHeaders.CONTENT_SECURITY_POLICY)
                .hasHeader("X-Content-Type-Options", "nosniff")
                .hasHeader("X-Frame-Options", "DENY")
                .hasHeader("Referrer-Policy", "no-referrer")
                .hasHeader("Permissions-Policy", ApiSecurityHeaders.PERMISSIONS_POLICY)
                .hasHeader("Cross-Origin-Opener-Policy", "same-origin")
                .hasHeader("Cross-Origin-Resource-Policy", "same-site");
    }

    @Test
    void corsAllowsOnlyTheConfiguredOrigin() {
        assertThat(mvc.options()
                        .uri("/api/v1/events")
                        .header("Origin", "http://localhost:4200")
                        .header("Access-Control-Request-Method", "GET"))
                .hasStatus(200)
                .hasHeader("Access-Control-Allow-Origin", "http://localhost:4200");
        assertThat(mvc.options()
                        .uri("/api/v1/events")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .hasStatus(403);
    }

    @Test
    void oversizedBodiesGet413BeforeAuthentication() {
        assertThat(mvc.post()
                        .uri("/api/v1/admin/events")
                        .header("Authorization", "Bearer " + authServer.token("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "a".repeat(20_000) + "\"}"))
                .hasStatus(413);
    }
}
