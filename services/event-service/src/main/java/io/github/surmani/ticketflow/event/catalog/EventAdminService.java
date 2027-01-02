package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.venue.Venue;
import io.github.surmani.ticketflow.event.venue.VenueService;
import io.github.surmani.ticketflow.event.web.ConflictException;
import io.github.surmani.ticketflow.event.web.NotFoundException;
import io.github.surmani.ticketflow.event.web.PageResponse;
import io.github.surmani.ticketflow.event.web.SortParameter;
import io.github.surmani.ticketflow.event.web.Versions;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * Catalog administration. Every method needs the ADMIN role, checked here as well as by URL.
 *
 * <p>Status rules:
 *
 * <ul>
 *   <li>{@code DRAFT} → {@code PUBLISHED}, only before the event starts;
 *   <li>{@code DRAFT} or {@code PUBLISHED} → {@code CANCELLED}, final: a cancelled event can no longer change;
 *   <li>only drafts can be deleted. A published event may have been seen (and, later, sold), so it is cancelled
 *       instead, keeping its history.
 * </ul>
 *
 * Every change to an existing event needs the version the admin read (see {@link Versions}).
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class EventAdminService {

    static final Set<String> SORTABLE = Set.of("startsAt", "name", "createdAt", "updatedAt");

    private final EventRepository events;
    private final VenueService venues;
    private final Clock clock;

    EventAdminService(EventRepository events, VenueService venues, Clock clock) {
        this.events = events;
        this.venues = venues;
        this.clock = clock;
    }

    /** Every event matching the filters, in any status unless one is given. */
    @Transactional(readOnly = true)
    public PageResponse<AdminEventResponse> list(
            EventStatus status, EventSearch search, String sort, int page, int size) {
        PageRequest request = PageRequest.of(page, size, SortParameter.parse(sort, SORTABLE, "startsAt"));
        return PageResponse.of(
                events.findAll(search.withStatus(status), request).map(AdminEventResponse::of));
    }

    @Transactional(readOnly = true)
    public AdminEventResponse get(UUID id) {
        return AdminEventResponse.of(find(id));
    }

    @Transactional
    public AdminEventResponse create(EventRequest request) {
        Instant now = clock.instant();
        Event event = Event.draft(
                request.name(), request.description(), request.startsAt(), request.category(), venue(request), now);
        return AdminEventResponse.of(events.saveAndFlush(event));
    }

    @Transactional
    public AdminEventResponse update(UUID id, long expectedVersion, EventRequest request) {
        Event event = find(id);
        Versions.requireCurrent(event.getVersion(), expectedVersion);
        requireNotCancelled(event);
        event.change(
                request.name(),
                request.description(),
                request.startsAt(),
                request.category(),
                venue(request),
                clock.instant());
        return AdminEventResponse.of(events.saveAndFlush(event));
    }

    @Transactional
    public AdminEventResponse publish(UUID id, long expectedVersion) {
        Event event = find(id);
        Versions.requireCurrent(event.getVersion(), expectedVersion);
        Instant now = clock.instant();
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new ConflictException("Not a draft", "Only draft events can be published.");
        }
        if (!event.getStartsAt().isAfter(now)) {
            throw new ConflictException("Event already started", "An event cannot be published after it starts.");
        }
        event.publish(now);
        return AdminEventResponse.of(events.saveAndFlush(event));
    }

    @Transactional
    public AdminEventResponse cancel(UUID id, long expectedVersion) {
        Event event = find(id);
        Versions.requireCurrent(event.getVersion(), expectedVersion);
        requireNotCancelled(event);
        event.cancel(clock.instant());
        return AdminEventResponse.of(events.saveAndFlush(event));
    }

    @Transactional
    public void delete(UUID id, long expectedVersion) {
        Event event = find(id);
        Versions.requireCurrent(event.getVersion(), expectedVersion);
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new ConflictException(
                    "Not a draft", "Only draft events can be deleted. Cancel a published event instead.");
        }
        events.delete(event);
        events.flush();
    }

    private Event find(UUID id) {
        return events.findWithVenueById(id).orElseThrow(EventCatalogService::notFound);
    }

    private Venue venue(EventRequest request) {
        try {
            return venues.find(request.venueId());
        } catch (NotFoundException e) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.UNPROCESSABLE_CONTENT, "venueId does not name an existing venue.");
            problem.setTitle("Unknown venue");
            throw new ErrorResponseException(HttpStatus.UNPROCESSABLE_CONTENT, problem, null);
        }
    }

    private static void requireNotCancelled(Event event) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("Event cancelled", "A cancelled event can no longer be changed.");
        }
    }
}
