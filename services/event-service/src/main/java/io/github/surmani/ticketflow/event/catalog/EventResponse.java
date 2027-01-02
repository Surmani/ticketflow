package io.github.surmani.ticketflow.event.catalog;

import java.time.Instant;
import java.util.UUID;

/** An event as the public sees it: no status, version or timestamps. */
public record EventResponse(
        UUID id, String name, String description, Instant startsAt, EventCategory category, VenueSummary venue) {

    static EventResponse of(Event event) {
        return new EventResponse(
                event.getId(),
                event.getName(),
                event.getDescription(),
                event.getStartsAt(),
                event.getCategory(),
                VenueSummary.of(event.getVenue()));
    }
}
