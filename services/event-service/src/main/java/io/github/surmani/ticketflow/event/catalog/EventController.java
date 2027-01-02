package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The public catalog: no token needed. */
@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events", description = "The public catalog: published events only.")
class EventController {

    private final EventCatalogService catalog;

    EventController(EventCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @Operation(
            operationId = "listEvents",
            summary = "List published events",
            description = "Without from, only upcoming events are listed.")
    PageResponse<EventResponse> list(
            @Parameter(description = "Only this category") @RequestParam(required = false) EventCategory category,
            @Parameter(description = "Only events at venues in this city (case-insensitive)")
                    @RequestParam(required = false)
                    @Size(max = 100)
                    String city,
            @Parameter(description = "Events starting at or after this instant (ISO-8601, e.g. 2027-05-01T00:00:00Z)")
                    @RequestParam(required = false)
                    Instant from,
            @Parameter(description = "Events starting before this instant (ISO-8601)") @RequestParam(required = false)
                    Instant to,
            @Parameter(description = "startsAt or name, optionally followed by ,asc or ,desc")
                    @RequestParam(required = false)
                    @Size(max = 30)
                    String sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.publishedEvents(new EventSearch(category, city, from, to), sort, page, size);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getEvent", summary = "Get a published event")
    EventResponse get(@PathVariable UUID id) {
        return catalog.publishedEvent(id);
    }
}
