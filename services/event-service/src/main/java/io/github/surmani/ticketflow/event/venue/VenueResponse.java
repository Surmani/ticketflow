package io.github.surmani.ticketflow.event.venue;

import java.util.UUID;

/** A venue as everyone sees it. */
public record VenueResponse(UUID id, String name, String city, String address, int capacity) {

    static VenueResponse of(Venue venue) {
        return new VenueResponse(
                venue.getId(), venue.getName(), venue.getCity(), venue.getAddress(), venue.getCapacity());
    }
}
