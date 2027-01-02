package io.github.surmani.ticketflow.event.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.event.support.PostgresTestcontainer;
import io.github.surmani.ticketflow.event.support.TestAuthServerConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** With EVENT_API_DOCS_ENABLED=true, the OpenAPI description and Swagger UI are served, read-only. */
@SpringBootTest(properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
@AutoConfigureMockMvc
@Import({PostgresTestcontainer.class, TestAuthServerConfiguration.class})
class ApiDocsIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void describesEveryRouteAndTheBearerScheme() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(200).bodyJson().isLenientlyEqualTo("""
                        {"info":{"title":"TicketFlow event-service","version":"v1"},
                         "components":{"securitySchemes":{"bearer":{"type":"http","scheme":"bearer"}}}}""");
        assertThat(mvc.get().uri("/v3/api-docs"))
                .bodyJson()
                .extractingPath("$.paths")
                .asMap()
                .containsKeys(
                        "/api/v1/events",
                        "/api/v1/events/{id}",
                        "/api/v1/venues",
                        "/api/v1/admin/events/{id}/publish",
                        "/api/v1/admin/venues/{id}");
        assertThat(mvc.get().uri("/v3/api-docs"))
                .bodyJson()
                .extractingPath("$.paths['/api/v1/admin/events'].post.security[0]")
                .asMap()
                .containsKey("bearer");
    }

    @Test
    void swaggerUiIsServedWithItsOwnContentSecurityPolicy() {
        assertThat(mvc.get().uri("/swagger-ui/index.html"))
                .hasStatus(200)
                .hasHeader(
                        "Content-Security-Policy",
                        "default-src 'none'; script-src 'self';"
                                + " style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self';"
                                + " frame-ancestors 'none'; base-uri 'none'; form-action 'none'")
                .hasHeader("X-Frame-Options", "DENY");
    }

    @Test
    void docsAreReadOnlyAndTheApiKeepsItsRules() {
        assertThat(mvc.post().uri("/v3/api-docs")).hasStatus(403);
        assertThat(mvc.get().uri("/api/v1/admin/events")).hasStatus(401);
    }
}
