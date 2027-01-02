package io.github.surmani.ticketflow.event.venue;

import java.time.Instant;
import java.util.UUID;

/**
 * A venue as admins see it. Its {@code version} is also sent as the {@code ETag} header, which an update must send back
 * in {@code If-Match}: a change based on an outdated copy is refused instead of overwriting someone else's.
 */
public record AdminVenueResponse(
        UUID id,
        String name,
        String city,
        String address,
        int capacity,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    static AdminVenueResponse of(Venue venue) {
        return new AdminVenueResponse(
                venue.getId(),
                venue.getName(),
                venue.getCity(),
                venue.getAddress(),
                venue.getCapacity(),
                venue.getVersion(),
                venue.getCreatedAt(),
                venue.getUpdatedAt());
    }
}
