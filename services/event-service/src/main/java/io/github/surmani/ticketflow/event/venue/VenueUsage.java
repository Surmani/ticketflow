package io.github.surmani.ticketflow.event.venue;

import java.util.UUID;

/** Tells whether events still take place at a venue, so a venue in use is never deleted. */
public interface VenueUsage {

    boolean hasEvents(UUID venueId);
}
