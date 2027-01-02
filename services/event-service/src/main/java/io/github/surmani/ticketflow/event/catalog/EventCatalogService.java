package io.github.surmani.ticketflow.event.catalog;

import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads the catalog: published events for everyone, every event for admins. */
@Service
public class EventCatalogService {

    private static final Sort BY_START = Sort.by("startsAt", "id");

    private final EventRepository events;

    EventCatalogService(EventRepository events) {
        this.events = events;
    }

    /** Published events, soonest first. */
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> publishedEvents(int page, int size) {
        return PageResponse.of(events.findByStatus(EventStatus.PUBLISHED, PageRequest.of(page, size, BY_START))
                .map(EventResponse::of));
    }

    /** A published event; drafts and cancelled events are reported as not found. */
    @Transactional(readOnly = true)
    public EventResponse publishedEvent(UUID id) {
        return events.findByIdAndStatus(id, EventStatus.PUBLISHED)
                .map(EventResponse::of)
                .orElseThrow(EventNotFoundException::new);
    }

    /** Every event, optionally only one status, soonest first. Admins only. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResponse<AdminEventResponse> allEvents(EventStatus status, int page, int size) {
        PageRequest request = PageRequest.of(page, size, BY_START);
        return PageResponse.of((status == null ? events.findAll(request) : events.findByStatus(status, request))
                .map(AdminEventResponse::of));
    }
}
