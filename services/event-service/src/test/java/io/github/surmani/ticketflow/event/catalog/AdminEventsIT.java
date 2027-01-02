package io.github.surmani.ticketflow.event.catalog;

import static io.github.surmani.ticketflow.event.support.TestCatalog.draft;
import static io.github.surmani.ticketflow.event.support.TestCatalog.published;
import static java.time.Duration.ofDays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import io.github.surmani.ticketflow.event.support.EventServiceIntegrationTest;
import io.github.surmani.ticketflow.event.support.TestAuthServer;
import io.github.surmani.ticketflow.event.support.TestCatalog;
import io.github.surmani.ticketflow.event.venue.Venue;
import io.github.surmani.ticketflow.event.venue.VenueRepository;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Catalog administration: admins only, with status rules and optimistic locking through ETag and If-Match. */
@EventServiceIntegrationTest
class AdminEventsIT {

    private static final String EVENTS = "/api/v1/admin/events";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAuthServer authServer;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EventAdminService adminService;

    private TestCatalog catalog;
    private Venue arena;
    private String admin;

    @BeforeEach
    void setUp() {
        catalog = new TestCatalog(venueRepository, eventRepository);
        catalog.clear();
        arena = catalog.venue("Arena", "São Paulo");
        admin = "Bearer " + authServer.token("CUSTOMER", "ADMIN");
    }

    @Test
    void fullLifecycleFromDraftToCancelled() throws Exception {
        MvcTestResult created = send(mvc.post().uri(EVENTS), body("Rock festival", arena.getId()), null);
        assertThat(created).hasStatus(201).hasHeader("ETag", "\"0\"").bodyJson().isLenientlyEqualTo("""
                        {"name":"Rock festival","category":"FESTIVAL","status":"DRAFT","version":0,
                         "venue":{"name":"Arena","city":"São Paulo"}}""");
        String id = read(created, "$.id");
        assertThat(created.getResponse().getHeader("Location")).isEqualTo(EVENTS + "/" + id);
        assertThat(mvc.get().uri("/api/v1/events/" + id))
                .as("drafts are not public")
                .hasStatus(404);

        MvcTestResult updated =
                send(mvc.put().uri(EVENTS + "/" + id), body("Rock festival 2027", arena.getId()), "\"0\"");
        assertThat(updated).hasStatus(200).hasHeader("ETag", "\"1\"");
        assertThat(read(updated, "$.name")).isEqualTo("Rock festival 2027");

        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/publish"), null))
                .as("status changes need If-Match too")
                .hasStatus(428);
        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/publish"), "\"0\""))
                .as("publishing an outdated view")
                .hasStatus(412);
        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/publish"), "\"1\""))
                .hasStatus(200)
                .hasHeader("ETag", "\"2\"")
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("PUBLISHED");
        assertThat(mvc.get().uri("/api/v1/events/" + id))
                .as("published events are public")
                .hasStatus(200);
        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/publish"), "\"2\""))
                .hasStatus(409)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Not a draft");
        assertThat(change(mvc.delete().uri(EVENTS + "/" + id), "\"2\""))
                .as("published events are cancelled, not deleted")
                .hasStatus(409);

        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/cancel"), "\"1\""))
                .as("cancelling an outdated view: the event was published since")
                .hasStatus(412);
        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/cancel"), "\"2\""))
                .hasStatus(200)
                .hasHeader("ETag", "\"3\"")
                .bodyJson()
                .extractingPath("$.status")
                .isEqualTo("CANCELLED");
        assertThat(mvc.get().uri("/api/v1/events/" + id))
                .as("cancelled events leave the catalog")
                .hasStatus(404);
        assertThat(send(mvc.put().uri(EVENTS + "/" + id), body("Back again", arena.getId()), "\"3\""))
                .hasStatus(409)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Event cancelled");
        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/cancel"), "\"3\""))
                .hasStatus(409);
        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/publish"), "\"3\""))
                .hasStatus(409);
    }

    @Test
    void updatesNeedTheCurrentEtag() {
        UUID id = catalog.event("Show", arena, EventCategory.CONCERT, ofDays(10), draft())
                .getId();
        String uri = EVENTS + "/" + id;

        assertThat(mvc.get().uri(uri).header("Authorization", admin))
                .hasStatus(200)
                .hasHeader("ETag", "\"0\"");
        assertThat(send(mvc.put().uri(uri), body("No precondition", arena.getId()), null))
                .hasStatus(428)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Precondition required");
        for (String bad : new String[] {"0", "\"abc\"", "\"-1\"", "\"99999999999999999999\""}) {
            assertThat(send(mvc.put().uri(uri), body("Bad precondition", arena.getId()), bad))
                    .as(bad)
                    .hasStatus(400);
        }
        assertThat(send(mvc.put().uri(uri), body("Any version", arena.getId()), "*"))
                .as("* would skip the version check")
                .hasStatus(428);
        assertThat(send(mvc.put().uri(uri), body("Weak tag", arena.getId()), "W/\"0\""))
                .as("weak tags never match the strong comparison")
                .hasStatus(412);
        assertThat(send(mvc.put().uri(uri), body("First admin", arena.getId()), "\"0\""))
                .hasStatus(200);
        assertThat(send(mvc.put().uri(uri), body("Second admin, stale copy", arena.getId()), "\"0\""))
                .hasStatus(412)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Changed by someone else");
        assertThat(eventRepository.findById(id))
                .get()
                .extracting(Event::getName)
                .isEqualTo("First admin");
    }

    @Test
    void invalidEventsAreRefused() {
        assertThat(send(mvc.post().uri(EVENTS), body("Ghost venue", UUID.randomUUID()), null))
                .hasStatus(422)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Unknown venue");
        String venue = arena.getId().toString();
        for (String json : new String[] {
            "{\"name\":\"Past\",\"startsAt\":\"2020-01-01T00:00:00Z\",\"category\":\"OTHER\",\"venueId\":\"" + venue
                    + "\"}",
            "{\"name\":\" \",\"startsAt\":\"" + future() + "\",\"category\":\"OTHER\",\"venueId\":\"" + venue + "\"}",
            "{\"name\":\"Bell\\u0007\",\"startsAt\":\"" + future() + "\",\"category\":\"OTHER\",\"venueId\":\"" + venue
                    + "\"}",
            "{\"name\":\"Fake log\\nINFO admin logged in\",\"startsAt\":\"" + future() + "\",\"category\":\"OTHER\","
                    + "\"venueId\":\"" + venue + "\"}",
            "{\"name\":\"No category\",\"startsAt\":\"" + future() + "\",\"venueId\":\"" + venue + "\"}",
            "{\"name\":\"Bad category\",\"startsAt\":\"" + future() + "\",\"category\":\"PICNIC\",\"venueId\":\""
                    + venue + "\"}",
            "{\"name\":\"" + "x".repeat(201) + "\",\"startsAt\":\"" + future()
                    + "\",\"category\":\"OTHER\",\"venueId\":\"" + venue + "\"}"
        }) {
            assertThat(send(mvc.post().uri(EVENTS), json, null)).as(json).hasStatus(400);
        }
        assertThat(eventRepository.count()).isZero();
    }

    @Test
    void descriptionsKeepLineBreaksAndAreTrimmed() {
        String json = "{\"name\":\"  Padded  \",\"description\":\"Line one\\nLine two\\tend  \",\"startsAt\":\""
                + future() + "\",\"category\":\"OTHER\",\"venueId\":\"" + arena.getId() + "\"}";
        assertThat(send(mvc.post().uri(EVENTS), json, null))
                .hasStatus(201)
                .bodyJson()
                .isLenientlyEqualTo("{\"name\":\"Padded\",\"description\":\"Line one\\nLine two\\tend\"}");
    }

    @Test
    void eventsThatAlreadyStartedCannotBePublished() {
        UUID id = catalog.event("Yesterday", arena, EventCategory.OTHER, ofDays(-1), draft())
                .getId();

        assertThat(change(mvc.post().uri(EVENTS + "/" + id + "/publish"), "\"0\""))
                .hasStatus(409)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Event already started");
    }

    @Test
    void draftsCanBeDeletedWithTheCurrentEtag() {
        UUID id = catalog.event("Draft", arena, EventCategory.OTHER, ofDays(3), draft())
                .getId();
        String uri = EVENTS + "/" + id;

        assertThat(change(mvc.delete().uri(uri), null)).hasStatus(428);
        assertThat(change(mvc.delete().uri(uri), "\"1\"")).hasStatus(412);
        assertThat(change(mvc.delete().uri(uri), "\"0\"")).hasStatus(204);
        assertThat(change(mvc.delete().uri(uri), "\"0\"")).hasStatus(404);
        assertThat(mvc.get().uri(uri).header("Authorization", admin)).hasStatus(404);
        assertThat(change(mvc.post().uri(EVENTS + "/" + UUID.randomUUID() + "/publish"), "\"0\""))
                .hasStatus(404);
    }

    @Test
    void adminsSeeEveryEventWithFilters() {
        Venue club = catalog.venue("Club", "Recife");
        catalog.event("Published", arena, EventCategory.CONCERT, ofDays(1), published());
        catalog.event("Draft", club, EventCategory.COMEDY, ofDays(2), draft());
        catalog.event("Past draft", club, EventCategory.COMEDY, ofDays(-2), draft());

        assertThat(mvc.get().uri(EVENTS).header("Authorization", admin))
                .hasStatus(200)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items":[{"name":"Past draft"},{"name":"Published","status":"PUBLISHED"},
                                  {"name":"Draft","status":"DRAFT"}],
                         "totalItems":3}""");
        assertThat(mvc.get()
                        .uri(EVENTS + "?status=DRAFT&city=recife&sort=name,desc")
                        .header("Authorization", admin))
                .bodyJson()
                .isLenientlyEqualTo("{\"items\":[{\"name\":\"Past draft\"},{\"name\":\"Draft\"}],\"totalItems\":2}");
        assertThat(mvc.get().uri(EVENTS + "?category=CONCERT").header("Authorization", admin))
                .bodyJson()
                .extractingPath("$.totalItems")
                .isEqualTo(1);
        assertThat(mvc.get().uri(EVENTS + "?sort=updatedAt,desc").header("Authorization", admin))
                .hasStatus(200);
        assertThat(mvc.get().uri(EVENTS + "?status=NOPE").header("Authorization", admin))
                .hasStatus(400);
        assertThat(mvc.get().uri(EVENTS + "?sort=version").header("Authorization", admin))
                .hasStatus(400);
    }

    @Test
    void adminRoutesRefuseAnonymousAndNonAdminCallers() {
        UUID id = catalog.event("Draft", arena, EventCategory.OTHER, ofDays(3), draft())
                .getId();
        assertThat(mvc.get().uri(EVENTS)).hasStatus(401);
        assertThat(mvc.post().uri(EVENTS + "/" + id + "/publish")).hasStatus(401);
        for (String[] roles : new String[][] {{"CUSTOMER"}, {"CUSTOMER", "ORGANIZER"}, {}}) {
            String token = "Bearer " + authServer.token(roles);
            assertThat(mvc.get().uri(EVENTS).header("Authorization", token)).hasStatus(403);
            assertThat(mvc.post().uri(EVENTS + "/" + id + "/publish").header("Authorization", token))
                    .hasStatus(403);
            assertThat(mvc.delete().uri(EVENTS + "/" + id).header("Authorization", token))
                    .hasStatus(403);
        }
        assertThat(eventRepository.findById(id))
                .get()
                .extracting(Event::getStatus)
                .isEqualTo(EventStatus.DRAFT);
    }

    @Test
    void serviceMethodsAreProtectedEvenWithoutTheUrlRule() {
        // Defense in depth: called directly, without a request, admin operations still need an admin.
        assertThatThrownBy(() -> adminService.list(null, EventSearch.none(), null, 0, 10))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        assertThatThrownBy(() -> adminService.delete(UUID.randomUUID(), 0))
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
        assertThat(mvc.get().uri("/v3/api-docs"))
                .as("API docs are off by default")
                .hasStatus(401);
        assertThat(mvc.get().uri("/actuator/health")).hasStatus(200);
    }

    private MvcTestResult send(MockMvcRequestBuilder request, String json, String ifMatch) {
        request.header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
        if (ifMatch != null) {
            request.header("If-Match", ifMatch);
        }
        return request.exchange();
    }

    private MvcTestResult change(MockMvcRequestBuilder request, String ifMatch) {
        request.header("Authorization", admin);
        if (ifMatch != null) {
            request.header("If-Match", ifMatch);
        }
        return request.exchange();
    }

    private static String body(String name, UUID venueId) {
        return "{\"name\":\"" + name + "\",\"description\":\"Open air\",\"startsAt\":\"" + future()
                + "\",\"category\":\"FESTIVAL\",\"venueId\":\"" + venueId + "\"}";
    }

    private static Instant future() {
        return Instant.parse("2030-06-01T20:00:00Z");
    }

    private static String read(MvcTestResult result, String path) throws UnsupportedEncodingException {
        return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
    }
}
