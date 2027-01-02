package io.github.surmani.ticketflow.event.catalog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Catalog administration. Admins only (checked by URL in the security rules and here). */
@RestController
@RequestMapping("/api/v1/admin/events")
@PreAuthorize("hasRole('ADMIN')")
class AdminEventController {

    private final EventCatalogService catalog;

    AdminEventController(EventCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    PageResponse<AdminEventResponse> list(
            @RequestParam(required = false) EventStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return catalog.allEvents(status, page, size);
    }
}
