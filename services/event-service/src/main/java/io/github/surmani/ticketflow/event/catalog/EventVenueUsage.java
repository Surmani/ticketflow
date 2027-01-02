package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.venue.VenueUsage;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** A venue is in use while any event, in any status, takes place there. */
@Component
class EventVenueUsage implements VenueUsage {

    private final EventRepository events;

    EventVenueUsage(EventRepository events) {
        this.events = events;
    }

    @Override
    public boolean hasEvents(UUID venueId) {
        return events.existsByVenueId(venueId);
    }
}
