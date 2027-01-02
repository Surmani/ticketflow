package io.github.surmani.ticketflow.event.support;

import io.github.surmani.ticketflow.event.catalog.Event;
import io.github.surmani.ticketflow.event.catalog.EventCategory;
import io.github.surmani.ticketflow.event.catalog.EventRepository;
import io.github.surmani.ticketflow.event.venue.Venue;
import io.github.surmani.ticketflow.event.venue.VenueRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Consumer;

/** Creates venues and events straight in the database, for tests that need existing data. */
public final class TestCatalog {

    private final VenueRepository venues;
    private final EventRepository events;

    public TestCatalog(VenueRepository venues, EventRepository events) {
        this.venues = venues;
        this.events = events;
    }

    public void clear() {
        events.deleteAllInBatch();
        venues.deleteAllInBatch();
    }

    public Venue venue(String name, String city) {
        return venues.saveAndFlush(new Venue(name, city, "1 Main Street", 1000, Instant.now()));
    }

    /** An event starting {@code startsIn} from now (negative for a past event), changed by {@code status}. */
    public Event event(String name, Venue venue, EventCategory category, Duration startsIn, Consumer<Event> status) {
        // PostgreSQL keeps microseconds: without this, values read back would differ from the ones saved.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Event event = Event.draft(name, "About " + name, now.plus(startsIn), category, venue, now);
        status.accept(event);
        return events.saveAndFlush(event);
    }

    public static Consumer<Event> published() {
        return event -> event.publish(Instant.now());
    }

    public static Consumer<Event> cancelled() {
        return event -> event.cancel(Instant.now());
    }

    public static Consumer<Event> draft() {
        return event -> {};
    }
}
