package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.web.PageResponse;
import io.github.surmani.ticketflow.event.web.Versions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Catalog administration. Admins only (checked by URL in the security rules and here). */
@RestController
@RequestMapping("/api/v1/admin/events")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Event administration", description = "Admins only.")
@SecurityRequirement(name = "bearer")
class AdminEventController {

    private final EventAdminService admin;

    AdminEventController(EventAdminService admin) {
        this.admin = admin;
    }

    @GetMapping
    @Operation(operationId = "listEventsForAdmin", summary = "List events in any status")
    PageResponse<AdminEventResponse> list(
            @Parameter(description = "Only this status") @RequestParam(required = false) EventStatus status,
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
            @Parameter(description = "startsAt, name, createdAt or updatedAt, optionally followed by ,asc or ,desc")
                    @RequestParam(required = false)
                    @Size(max = 30)
                    String sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return admin.list(status, new EventSearch(category, city, from, to), sort, page, size);
    }

    @PostMapping
    @Operation(
            operationId = "createEvent",
            summary = "Create an event",
            description = "Created as a draft, invisible to the public.")
    ResponseEntity<AdminEventResponse> create(@Valid @RequestBody EventRequest request) {
        AdminEventResponse created = admin.create(request);
        return ResponseEntity.created(URI.create("/api/v1/admin/events/" + created.id()))
                .eTag(Versions.etag(created.version()))
                .body(created);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getEventForAdmin", summary = "Get an event with its ETag")
    ResponseEntity<AdminEventResponse> get(@PathVariable UUID id) {
        return withEtag(admin.get(id));
    }

    @PutMapping("/{id}")
    @Operation(
            operationId = "updateEvent",
            summary = "Update an event",
            description = "Send the ETag you read in If-Match: 428 without it, 412 if someone changed the event since."
                    + " Cancelled events cannot change (409).")
    ResponseEntity<AdminEventResponse> update(
            @PathVariable UUID id,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody EventRequest request) {
        return withEtag(admin.update(id, Versions.fromIfMatch(ifMatch), request));
    }

    @PostMapping("/{id}/publish")
    @Operation(
            operationId = "publishEvent",
            summary = "Publish a draft",
            description = "Only drafts, and only before the event starts (409). Needs If-Match like an update.")
    ResponseEntity<AdminEventResponse> publish(
            @PathVariable UUID id, @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        return withEtag(admin.publish(id, Versions.fromIfMatch(ifMatch)));
    }

    @PostMapping("/{id}/cancel")
    @Operation(
            operationId = "cancelEvent",
            summary = "Cancel an event",
            description = "Final: a cancelled event can no longer change. Needs If-Match like an update.")
    ResponseEntity<AdminEventResponse> cancel(
            @PathVariable UUID id, @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        return withEtag(admin.cancel(id, Versions.fromIfMatch(ifMatch)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            operationId = "deleteEvent",
            summary = "Delete a draft",
            description = "Published events are cancelled instead (409). Needs If-Match like an update.")
    void delete(@PathVariable UUID id, @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        admin.delete(id, Versions.fromIfMatch(ifMatch));
    }

    private static ResponseEntity<AdminEventResponse> withEtag(AdminEventResponse event) {
        return ResponseEntity.ok().eTag(Versions.etag(event.version())).body(event);
    }
}
