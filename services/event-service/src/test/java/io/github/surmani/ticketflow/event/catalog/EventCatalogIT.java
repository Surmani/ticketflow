package io.github.surmani.ticketflow.event.catalog;

import static io.github.surmani.ticketflow.event.support.TestCatalog.cancelled;
import static io.github.surmani.ticketflow.event.support.TestCatalog.draft;
import static io.github.surmani.ticketflow.event.support.TestCatalog.published;
import static java.time.Duration.ofDays;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import io.github.surmani.ticketflow.event.support.TestCatalog;
import io.github.surmani.ticketflow.event.venue.Venue;
import io.github.surmani.ticketflow.event.venue.VenueRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The public catalog: anyone can browse upcoming published events, with filters, sorting and paging. */
@EventServiceIntegrationTest
class EventCatalogIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAuthServer authServer;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private EventRepository eventRepository;

    private Event rock;
    private Event draftShow;
    private Event cancelledShow;

    @BeforeEach
    void createCatalog() {
        TestCatalog catalog = new TestCatalog(venueRepository, eventRepository);
        catalog.clear();
        Venue arena = catalog.venue("Arena", "São Paulo");
        Venue theater = catalog.venue("Old Theater", "Curitiba");
        rock = catalog.event("Rock festival", arena, EventCategory.FESTIVAL, ofDays(10), published());
        catalog.event("Jazz night", theater, EventCategory.CONCERT, ofDays(20), published());
        catalog.event("Ballet", theater, EventCategory.THEATER, ofDays(30), published());
        catalog.event("Last year's show", arena, EventCategory.CONCERT, ofDays(-5), published());
        draftShow = catalog.event("Secret show", arena, EventCategory.CONCERT, ofDays(5), draft());
        cancelledShow = catalog.event("Called off", arena, EventCategory.CONCERT, ofDays(7), cancelled());
    }

    @Test
    void anyoneCanListUpcomingPublishedEventsSoonestFirst() {
        assertThat(mvc.get().uri("/api/v1/events")).hasStatus(200).bodyJson().isLenientlyEqualTo("""
                        {"items":[{"name":"Rock festival"},{"name":"Jazz night"},{"name":"Ballet"}],
                         "page":0,"size":20,"totalItems":3,"totalPages":1}
                        """);
    }

    @Test
    void publicResponsesShowTheVenueButNoStatusOrInternalFields() {
        assertThat(mvc.get().uri("/api/v1/events/" + rock.getId()))
                .hasStatus(200)
                .bodyJson()
                .isStrictlyEqualTo("""
                        {"id":"%s","name":"Rock festival","description":"About Rock festival","startsAt":"%s",
                         "category":"FESTIVAL",
                         "venue":{"id":"%s","name":"Arena","city":"São Paulo"}}
                        """.formatted(
                        rock.getId(), rock.getStartsAt(), rock.getVenue().getId()));
    }

    @Test
    void filtersByCityIgnoringCaseAndByCategory() {
        assertThat(mvc.get().uri("/api/v1/events?city=curitiba"))
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Jazz night\"},{\"name\":\"Ballet\"}]}");
        assertThat(mvc.get().uri("/api/v1/events?city=  SÃO PAULO "))
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Rock festival\"}],\"totalItems\":1}");
        assertThat(mvc.get().uri("/api/v1/events?category=CONCERT&city=Curitiba"))
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Jazz night\"}],\"totalItems\":1}");
        assertThat(mvc.get().uri("/api/v1/events?city=Nowhere"))
                .bodyJson()
                .extractingPath("$.totalItems")
                .isEqualTo(0);
    }

    @Test
    void filtersByDateRangeAndShowsPastEventsOnlyWhenAsked() {
        Instant now = Instant.now();
        assertThat(mvc.get().uri("/api/v1/events?from={f}&to={t}", now.plus(ofDays(15)), now.plus(ofDays(25))))
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Jazz night\"}],\"totalItems\":1}");
        assertThat(mvc.get().uri("/api/v1/events?from={f}", now.minus(ofDays(30))))
                .bodyJson()
                .satisfies(
                        json -> assertThat(json).extractingPath("$.totalItems").isEqualTo(4),
                        json -> assertThat(json)
                                .extractingPath("$.items[0].name")
                                .isEqualTo("Last year's show"));
        assertThat(mvc.get().uri("/api/v1/events?to={t}", now.minus(ofDays(1))))
                .as("a range that ends in the past")
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Last year's show\"}],\"totalItems\":1}");
        assertThat(mvc.get().uri("/api/v1/events?from={f}&to={t}", now.plus(ofDays(2)), now.plus(ofDays(1))))
                .hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?from=yesterday")).hasStatus(400);
    }

    @Test
    void sortsOnlyByAllowedProperties() {
        assertThat(mvc.get().uri("/api/v1/events?sort=name")).bodyJson().isLenientlyEqualTo("""
                        {"items":[{"name":"Ballet"},{"name":"Jazz night"},{"name":"Rock festival"}]}""");
        assertThat(mvc.get().uri("/api/v1/events?sort=startsAt,DESC"))
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items":[{"name":"Ballet"},{"name":"Jazz night"},{"name":"Rock festival"}]}""");
        for (String sort : new String[] {"status", "venue.city", "name,sideways", "name,asc,desc", "createdAt"}) {
            assertThat(mvc.get().uri("/api/v1/events?sort={s}", sort)).as(sort).hasStatus(400);
        }
    }

    @Test
    void draftsCancelledAndUnknownEventsAllLookNotFound() {
        for (UUID id : new UUID[] {draftShow.getId(), cancelledShow.getId(), UUID.randomUUID()}) {
            assertThat(mvc.get().uri("/api/v1/events/" + id))
                    .hasStatus(404)
                    .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .bodyJson()
                    .isLenientlyEqualTo("{\"title\":\"Event not found\",\"status\":404}");
        }
    }

    @Test
    void pagingAndFiltersAreValidated() {
        assertThat(mvc.get().uri("/api/v1/events?size=1&page=1"))
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Jazz night\"}],\"totalPages\":3}");
        assertThat(mvc.get().uri("/api/v1/events?size=101")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?size=0")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?page=-1")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?page=10001")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?category=PICNIC")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events?city={c}", "x".repeat(101))).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/events/not-a-uuid")).hasStatus(400);
    }

    @Test
    void signedInUsersSeeTheSameCatalog() {
        assertThat(mvc.get().uri("/api/v1/events").header("Authorization", "Bearer " + authServer.token("CUSTOMER")))
                .hasStatus(200)
                .bodyJson()
                .extractingPath("$.totalItems")
                .isEqualTo(3);
    }

    @Test
    void anInvalidTokenIsRefusedEvenOnPublicEndpoints() {
        // Sending a token means "authenticate me": a bad one is an error, not an anonymous request.
        assertThat(mvc.get().uri("/api/v1/events").header("Authorization", "Bearer not-a-token"))
                .hasStatus(401);
    }
}
