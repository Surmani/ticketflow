package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.venue.Venue;
import java.util.UUID;

/** The venue of an event, as shown with the event. */
public record VenueSummary(UUID id, String name, String city) {

    static VenueSummary of(Venue venue) {
        return new VenueSummary(venue.getId(), venue.getName(), venue.getCity());
    }
}
