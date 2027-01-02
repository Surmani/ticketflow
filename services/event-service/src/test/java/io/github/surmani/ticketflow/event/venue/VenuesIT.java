package io.github.surmani.ticketflow.event.venue;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.event.catalog.EventCategory;
import io.github.surmani.ticketflow.event.catalog.EventRepository;
import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import io.github.surmani.ticketflow.event.support.TestCatalog;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Venues: public reads; admins create, update (with If-Match) and delete venues that have no events. */
@EventServiceIntegrationTest
class VenuesIT {

    private static final String ADMIN_VENUES = "/api/v1/admin/venues";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAuthServer authServer;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private EventRepository eventRepository;

    private TestCatalog catalog;
    private String admin;

    @BeforeEach
    void setUp() {
        catalog = new TestCatalog(venueRepository, eventRepository);
        catalog.clear();
        admin = "Bearer " + authServer.token("ADMIN");
    }

    @Test
    void anyoneCanListAndReadVenues() {
        Venue arena = catalog.venue("Arena", "São Paulo");
        catalog.venue("Club", "Recife");
        catalog.venue("Big Hall", "são paulo");

        assertThat(mvc.get().uri("/api/v1/venues")).hasStatus(200).bodyJson().isLenientlyEqualTo("""
                        {"items":[{"name":"Arena"},{"name":"Big Hall"},{"name":"Club"}],"totalItems":3}""");
        assertThat(mvc.get().uri("/api/v1/venues?city=SÃO PAULO&sort=name,desc"))
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Big Hall\"},{\"name\":\"Arena\"}],\"totalItems\":2}");
        String expected = "{\"id\":\"%s\",\"name\":\"Arena\",\"city\":\"São Paulo\","
                + "\"address\":\"1 Main Street\",\"capacity\":1000}";
        assertThat(mvc.get().uri("/api/v1/venues/" + arena.getId()))
                .hasStatus(200)
                .bodyJson()
                .isStrictlyEqualTo(expected.formatted(arena.getId()));
        assertThat(mvc.get().uri("/api/v1/venues/" + UUID.randomUUID()))
                .hasStatus(404)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Venue not found");
        assertThat(mvc.get().uri("/api/v1/venues?sort=address")).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/venues?sort=capacity,desc")).hasStatus(200);
    }

    @Test
    void adminsCreateUpdateAndDeleteVenues() throws Exception {
        MvcTestResult created = send(mvc.post().uri(ADMIN_VENUES), venue("  Arena  ", "Curitiba", 5000), null);
        assertThat(created)
                .hasStatus(201)
                .hasHeader("ETag", "\"0\"")
                .bodyJson()
                .isLenientlyEqualTo("{\"name\":\"Arena\",\"city\":\"Curitiba\",\"capacity\":5000,\"version\":0}");
        String id = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String uri = ADMIN_VENUES + "/" + id;

        assertThat(mvc.get().uri(uri).header("Authorization", admin))
                .hasStatus(200)
                .hasHeader("ETag", "\"0\"");
        assertThat(send(mvc.put().uri(uri), venue("Arena", "Curitiba", 6000), null))
                .hasStatus(428);
        assertThat(send(mvc.put().uri(uri), venue("Arena", "Curitiba", 6000), "\"0\""))
                .hasStatus(200)
                .hasHeader("ETag", "\"1\"")
                .bodyJson()
                .extractingPath("$.capacity")
                .isEqualTo(6000);
        assertThat(send(mvc.put().uri(uri), venue("Arena", "Curitiba", 7000), "\"0\""))
                .hasStatus(412);
        assertThat(send(mvc.put().uri(ADMIN_VENUES + "/" + UUID.randomUUID()), venue("X", "Y", 1), "\"0\""))
                .hasStatus(404);

        assertThat(mvc.delete().uri(uri).header("Authorization", admin))
                .as("no If-Match")
                .hasStatus(428);
        assertThat(mvc.delete().uri(uri).header("Authorization", admin).header("If-Match", "\"0\""))
                .as("outdated view")
                .hasStatus(412);
        assertThat(mvc.delete().uri(uri).header("Authorization", admin).header("If-Match", "\"1\""))
                .hasStatus(204);
        assertThat(mvc.get().uri("/api/v1/venues/" + id)).hasStatus(404);
    }

    @Test
    void venueNamesAreUniquePerCityIgnoringCase() {
        catalog.venue("Arena", "Curitiba");
        Venue other = catalog.venue("Club", "Curitiba");

        assertThat(send(mvc.post().uri(ADMIN_VENUES), venue("ARENA", "curitiba", 10), null))
                .hasStatus(409)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Venue already exists");
        assertThat(send(mvc.post().uri(ADMIN_VENUES), venue("Arena", "Recife", 10), null))
                .as("same name, other city")
                .hasStatus(201);
        assertThat(send(mvc.put().uri(ADMIN_VENUES + "/" + other.getId()), venue("arena", "Curitiba", 10), "\"0\""))
                .as("renaming onto another venue")
                .hasStatus(409);
        assertThat(send(mvc.put().uri(ADMIN_VENUES + "/" + other.getId()), venue("Club", "Curitiba", 20), "\"0\""))
                .as("keeping its own name")
                .hasStatus(200);
    }

    @Test
    void venuesWithEventsCannotBeDeleted() {
        Venue arena = catalog.venue("Arena", "Curitiba");
        catalog.event("Show", arena, EventCategory.CONCERT, Duration.ofDays(3), TestCatalog.cancelled());

        assertThat(mvc.delete()
                        .uri(ADMIN_VENUES + "/" + arena.getId())
                        .header("Authorization", admin)
                        .header("If-Match", "\"0\""))
                .hasStatus(409)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Venue in use");
        assertThat(venueRepository.existsById(arena.getId())).isTrue();
    }

    @Test
    void invalidVenuesAreRefused() {
        for (String json : new String[] {
            venue("Arena", "Curitiba", 0),
            venue("Arena", "Curitiba", 200_001),
            venue(" ", "Curitiba", 10),
            venue("Arena", "", 10),
            venue("Tab\\tname", "Curitiba", 10),
            venue("x".repeat(201), "Curitiba", 10),
            "{\"name\":\"Arena\",\"city\":\"Curitiba\",\"capacity\":10}",
            "{\"name\":\"Arena\",\"city\":\"Curitiba\",\"address\":\"1 Main St\",\"capacity\":\"many\"}"
        }) {
            assertThat(send(mvc.post().uri(ADMIN_VENUES), json, null)).as(json).hasStatus(400);
        }
        assertThat(venueRepository.count()).isZero();
    }

    @Test
    void onlyAdminsChangeVenues() {
        Venue arena = catalog.venue("Arena", "Curitiba");
        String customer = "Bearer " + authServer.token("CUSTOMER", "ORGANIZER");

        assertThat(mvc.post()
                        .uri(ADMIN_VENUES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(venue("Club", "Recife", 10)))
                .hasStatus(401);
        assertThat(mvc.post()
                        .uri(ADMIN_VENUES)
                        .header("Authorization", customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(venue("Club", "Recife", 10)))
                .hasStatus(403);
        assertThat(mvc.delete().uri(ADMIN_VENUES + "/" + arena.getId()).header("Authorization", customer))
                .hasStatus(403);
        assertThat(mvc.post()
                        .uri("/api/v1/venues")
                        .header("Authorization", customer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(venue("Club", "Recife", 10)))
                .as("the public path is read-only")
                .hasStatus(405);
        assertThat(venueRepository.count()).isEqualTo(1);
    }

    private MvcTestResult send(MockMvcTester.MockMvcRequestBuilder request, String json, String ifMatch) {
        request.header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
        if (ifMatch != null) {
            request.header("If-Match", ifMatch);
        }
        return request.exchange();
    }

    private static String venue(String name, String city, int capacity) {
        return "{\"name\":\"%s\",\"city\":\"%s\",\"address\":\"1 Main Street\",\"capacity\":%d}"
                .formatted(name, city, capacity);
    }
}
