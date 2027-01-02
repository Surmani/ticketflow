package io.github.surmani.ticketflow.event.venue;

import io.github.surmani.ticketflow.event.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Venues, public: no token needed. */
@RestController
@RequestMapping("/api/v1/venues")
@Tag(name = "Venues", description = "Places where events happen. Public.")
class VenueController {

    private final VenueService venues;

    VenueController(VenueService venues) {
        this.venues = venues;
    }

    @GetMapping
    @Operation(operationId = "listVenues", summary = "List venues")
    PageResponse<VenueResponse> list(
            @Parameter(description = "Only venues in this city (case-insensitive)")
                    @RequestParam(required = false)
                    @Size(max = 100)
                    String city,
            @Parameter(description = "name, city or capacity, optionally followed by ,asc or ,desc")
                    @RequestParam(required = false)
                    @Size(max = 30)
                    String sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return venues.list(city, sort, page, size);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getVenue", summary = "Get a venue")
    VenueResponse get(@PathVariable UUID id) {
        return venues.get(id);
    }
}
