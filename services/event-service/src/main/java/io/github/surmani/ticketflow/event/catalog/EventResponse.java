package io.github.surmani.ticketflow.event.catalog;

import java.time.Instant;
import java.util.UUID;

/** An event as the public sees it. */
public record EventResponse(UUID id, String name, String description, Instant startsAt) {

    static EventResponse of(Event event) {
        return new EventResponse(event.getId(), event.getName(), event.getDescription(), event.getStartsAt());
    }
}
