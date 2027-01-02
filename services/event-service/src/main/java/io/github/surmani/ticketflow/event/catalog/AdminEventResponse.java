package io.github.surmani.ticketflow.event.catalog;

import java.time.Instant;
import java.util.UUID;

/** An event as admins see it, including drafts and cancelled events. */
public record AdminEventResponse(
        UUID id, String name, String description, Instant startsAt, EventStatus status, Instant createdAt) {

    static AdminEventResponse of(Event event) {
        return new AdminEventResponse(
                event.getId(),
                event.getName(),
                event.getDescription(),
                event.getStartsAt(),
                event.getStatus(),
                event.getCreatedAt());
    }
}
