package io.github.surmani.ticketflow.event.catalog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The public catalog: no token needed. */
@RestController
@RequestMapping("/api/v1/events")
class EventController {

    private final EventCatalogService catalog;

    EventController(EventCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    PageResponse<EventResponse> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.publishedEvents(page, size);
    }

    @GetMapping("/{id}")
    EventResponse get(@PathVariable UUID id) {
        return catalog.publishedEvent(id);
    }
}
