package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.web.NotFoundException;
import io.github.surmani.ticketflow.event.web.PageResponse;
import io.github.surmani.ticketflow.event.web.SortParameter;
import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The public catalog: published events only. */
@Service
public class EventCatalogService {

    static final Set<String> SORTABLE = Set.of("startsAt", "name");

    private final EventRepository events;
    private final Clock clock;

    EventCatalogService(EventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    /** Published events matching the filters, soonest first by default. Without {@code from}, only upcoming ones. */
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> publishedEvents(EventSearch search, String sort, int page, int size) {
        PageRequest request = PageRequest.of(page, size, SortParameter.parse(sort, SORTABLE, "startsAt"));
        return PageResponse.of(
                events.findAll(search.withFromIfMissing(clock.instant()).withStatus(EventStatus.PUBLISHED), request)
                        .map(EventResponse::of));
    }

    /** A published event; drafts and cancelled events are reported as not found. */
    @Transactional(readOnly = true)
    public EventResponse publishedEvent(UUID id) {
        return events.findByIdAndStatus(id, EventStatus.PUBLISHED)
                .map(EventResponse::of)
                .orElseThrow(EventCatalogService::notFound);
    }

    static NotFoundException notFound() {
        return new NotFoundException("Event not found");
    }
}
