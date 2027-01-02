package io.github.surmani.ticketflow.event.catalog;

import java.time.Instant;
import java.util.UUID;

/**
 * An event as admins see it, including drafts and cancelled events. Its {@code version} is also sent as the
 * {@code ETag} header, which an update must send back in {@code If-Match}.
 */
public record AdminEventResponse(
        UUID id,
        String name,
        String description,
        Instant startsAt,
        EventCategory category,
        VenueSummary venue,
        EventStatus status,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    static AdminEventResponse of(Event event) {
        return new AdminEventResponse(
                event.getId(),
                event.getName(),
                event.getDescription(),
                event.getStartsAt(),
                event.getCategory(),
                VenueSummary.of(event.getVenue()),
                event.getStatus(),
                event.getVersion(),
                event.getCreatedAt(),
                event.getUpdatedAt());
    }
}
