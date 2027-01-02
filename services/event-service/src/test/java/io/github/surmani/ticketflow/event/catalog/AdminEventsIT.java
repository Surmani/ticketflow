package io.github.surmani.ticketflow.event.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Admin routes need a valid token with the ADMIN role; every other route needs a token by default. */
@EventServiceIntegrationTest
class AdminEventsIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private EventRepository events;

    @Autowired
    private EventCatalogService catalog;

    @Autowired
    private TestAuthServer authServer;

    @BeforeEach
    void createEvents() {
        events.deleteAll();
        Instant now = Instant.parse("2027-03-01T12:00:00Z");
        Event published = Event.draft("Published", null, now.plusSeconds(3600), now);
        published.publish();
        events.saveAndFlush(published);
        events.saveAndFlush(Event.draft("Draft", null, now.plusSeconds(7200), now));
    }

    @Test
    void adminsSeeEveryEventWithItsStatus() {
        assertThat(mvc.get()
                        .uri("/api/v1/admin/events")
                        .header("Authorization", "Bearer " + authServer.token("CUSTOMER", "ADMIN")))
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items":[{"name":"Published","status":"PUBLISHED"},{"name":"Draft","status":"DRAFT"}],
                         "totalItems":2}
                        """);
        assertThat(mvc.get()
                        .uri("/api/v1/admin/events?status=DRAFT")
                        .header("Authorization", "Bearer " + authServer.token("ADMIN")))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$.totalItems")
                .isEqualTo(1);
    }

    @Test
    void adminRoutesRefuseAnonymousAndNonAdminCallers() {
        assertThat(mvc.get().uri("/api/v1/admin/events")).hasStatus(401);
        for (String[] roles : new String[][] {{"CUSTOMER"}, {"CUSTOMER", "ORGANIZER"}, {}}) {
            assertThat(mvc.get()
                            .uri("/api/v1/admin/events")
                            .header("Authorization", "Bearer " + authServer.token(roles)))
                    .as(String.join(",", roles))
                    .hasStatus(403);
        }
    }

    @Test
    void invalidAdminQueriesGet400() {
        String admin = "Bearer " + authServer.token("ADMIN");
        assertThat(mvc.get().uri("/api/v1/admin/events?status=NOPE").header("Authorization", admin))
                .hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/admin/events?size=101").header("Authorization", admin))
                .hasStatus(400);
    }

    @Test
    void serviceMethodsAreProtectedEvenWithoutTheUrlRule() {
        // Defense in depth: called directly, without a request, the admin query still needs an admin.
        assertThatThrownBy(() -> catalog.allEvents(null, 0, 10))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    @Test
    void anyOtherRouteNeedsATokenByDefault() {
        assertThat(mvc.post()
                        .uri("/api/v1/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .as("not public just because it is under /events")
                .hasStatus(401);
        assertThat(mvc.get().uri("/api/v1/anything-else")).hasStatus(401);
        assertThat(mvc.get().uri("/actuator/health")).hasStatus(200);
    }
}
