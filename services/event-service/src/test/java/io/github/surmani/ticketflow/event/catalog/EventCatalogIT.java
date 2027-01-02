package io.github.surmani.ticketflow.event.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The public catalog: anyone can read published events; drafts and cancelled events stay hidden. */
@EventServiceIntegrationTest
class EventCatalogIT {

    private static final Instant NOW = Instant.parse("2027-03-01T12:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private EventRepository events;

    @Autowired
    private TestAuthServer authServer;

    private Event later;
    private Event sooner;
    private Event draft;
    private Event cancelled;

    @BeforeEach
    void createEvents() {
        events.deleteAll();
        later = save("Jazz night", NOW.plus(Duration.ofDays(20)), Event::publish);
        sooner = save("Rock festival", NOW.plus(Duration.ofDays(10)), Event::publish);
        draft = save("Secret show", NOW.plus(Duration.ofDays(5)), event -> {});
        cancelled = save("Called off", NOW.plus(Duration.ofDays(7)), Event::cancel);
    }

    @Test
    void anyoneCanListPublishedEventsSoonestFirst() {
        assertThat(mvc.get().uri("/api/v1/events")).hasStatus(200).bodyJson().isLenientlyEqualTo("""
                        {"items":[{"name":"Rock festival"},{"name":"Jazz night"}],
                         "page":0,"size":20,"totalItems":2,"totalPages":1}
                        """);
    }

    @Test
    void publicResponsesDoNotExposeTheStatusOrInternalFields() {
        assertThat(mvc.get().uri("/api/v1/events/" + sooner.getId()))
                .hasStatus(200)
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"id":"%s","name":"Rock festival","description":"About Rock festival",
                         "startsAt":"2027-03-11T12:00:00Z"}
                        """.formatted(sooner.getId()));
    }

    @Test
    void draftsCancelledAndUnknownEventsAllLookNotFound() {
        for (UUID id : new UUID[] {draft.getId(), cancelled.getId(), UUID.randomUUID()}) {
            assertThat(mvc.get().uri("/api/v1/events/" + id))
                    .hasStatus(404)
                    .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .bodyJson()
                    .isLenientlyEqualTo("{\"title\":\"Event not found\",\"status\":404}");
        }
    }

    @Test
    void pagingIsValidated() {
        assertThat(mvc.get().uri("/api/v1/events?size=1&page=1"))
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Jazz night\"}],\"totalPages\":2}");
        assertThat(mvc.get().uri("/api/v1/events?size=101")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?size=0")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?page=-1")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events/not-a-uuid")).hasStatus(400);
    }

    @Test
    void signedInUsersSeeTheSameCatalog() {
        assertThat(mvc.get().uri("/api/v1/events").header("Authorization", "Bearer " + authServer.token("CUSTOMER")))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$.totalItems")
                .isEqualTo(2);
    }

    @Test
    void anInvalidTokenIsRefusedEvenOnPublicEndpoints() {
        // Sending a token means "authenticate me": a bad one is an error, not an anonymous request.
        assertThat(mvc.get().uri("/api/v1/events").header("Authorization", "Bearer not-a-token"))
                .hasStatus(401);
    }

    private Event save(String name, Instant startsAt, java.util.function.Consumer<Event> change) {
        Event event = Event.draft(name, "About " + name, startsAt, NOW);
        change.accept(event);
        return events.saveAndFlush(event);
    }
}
