package io.github.surmani.ticketflow.event.venue;

import io.github.surmani.ticketflow.event.web.ConflictException;
import io.github.surmani.ticketflow.event.web.NotFoundException;
import io.github.surmani.ticketflow.event.web.PageResponse;
import io.github.surmani.ticketflow.event.web.SortParameter;
import io.github.surmani.ticketflow.event.web.Versions;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Venues: anyone can read them, only admins change them. */
@Service
public class VenueService {

    static final Set<String> SORTABLE = Set.of("name", "city", "capacity");

    private final VenueRepository venues;
    private final VenueUsage usage;
    private final Clock clock;

    VenueService(VenueRepository venues, VenueUsage usage, Clock clock) {
        this.venues = venues;
        this.usage = usage;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<VenueResponse> list(String city, String sort, int page, int size) {
        PageRequest request = PageRequest.of(page, size, SortParameter.parse(sort, SORTABLE, "name"));
        return PageResponse.of(
                (city == null || city.isBlank() ? venues.findAll(request) : venues.findByCity(city.strip(), request))
                        .map(VenueResponse::of));
    }

    @Transactional(readOnly = true)
    public VenueResponse get(UUID id) {
        return VenueResponse.of(find(id));
    }

    /** A venue, for other parts of the service (events are created at an existing venue). */
    @Transactional(readOnly = true)
    public Venue find(UUID id) {
        return venues.findById(id).orElseThrow(VenueService::notFound);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminVenueResponse getForAdmin(UUID id) {
        return AdminVenueResponse.of(find(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminVenueResponse create(VenueRequest request) {
        requireUniqueName(request, null);
        Venue venue = new Venue(request.name(), request.city(), request.address(), request.capacity(), clock.instant());
        return AdminVenueResponse.of(venues.saveAndFlush(venue));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminVenueResponse update(UUID id, long expectedVersion, VenueRequest request) {
        Venue venue = find(id);
        Versions.requireCurrent(venue.getVersion(), expectedVersion);
        requireUniqueName(request, id);
        venue.change(request.name(), request.city(), request.address(), request.capacity(), clock.instant());
        return AdminVenueResponse.of(venues.saveAndFlush(venue));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void delete(UUID id, long expectedVersion) {
        Venue venue = find(id);
        Versions.requireCurrent(venue.getVersion(), expectedVersion);
        if (usage.hasEvents(id)) {
            throw new ConflictException(
                    "Venue in use", "Events take place at this venue. Move or delete them before deleting the venue.");
        }
        venues.delete(venue);
        venues.flush();
    }

    private void requireUniqueName(VenueRequest request, UUID exceptId) {
        if (venues.existsByNameAndCity(request.name(), request.city(), exceptId)) {
            throw new ConflictException("Venue already exists", "A venue with this name already exists in this city.");
        }
    }

    static NotFoundException notFound() {
        return new NotFoundException("Venue not found");
    }
}
