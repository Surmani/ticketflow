package io.github.surmani.ticketflow.event.venue;

import io.github.surmani.ticketflow.event.web.Versions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Venue administration. Admins only (checked by URL in the security rules and here). */
@RestController
@RequestMapping("/api/v1/admin/venues")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Venue administration", description = "Admins only.")
@SecurityRequirement(name = "bearer")
class AdminVenueController {

    private final VenueService venues;

    AdminVenueController(VenueService venues) {
        this.venues = venues;
    }

    @PostMapping
    @Operation(operationId = "createVenue", summary = "Create a venue")
    ResponseEntity<AdminVenueResponse> create(@Valid @RequestBody VenueRequest request) {
        AdminVenueResponse created = venues.create(request);
        return ResponseEntity.created(URI.create("/api/v1/admin/venues/" + created.id()))
                .eTag(Versions.etag(created.version()))
                .body(created);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getVenueForAdmin", summary = "Get a venue with its ETag")
    ResponseEntity<AdminVenueResponse> get(@PathVariable UUID id) {
        return withEtag(venues.getForAdmin(id));
    }

    @PutMapping("/{id}")
    @Operation(
            operationId = "updateVenue",
            summary = "Update a venue",
            description = "Send the ETag you read in If-Match: 428 without it, 412 if someone changed the venue since.")
    ResponseEntity<AdminVenueResponse> update(
            @PathVariable UUID id,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody VenueRequest request) {
        return withEtag(venues.update(id, Versions.fromIfMatch(ifMatch), request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            operationId = "deleteVenue",
            summary = "Delete a venue",
            description = "Refused with 409 while events take place there. Needs If-Match like an update.")
    void delete(@PathVariable UUID id, @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        venues.delete(id, Versions.fromIfMatch(ifMatch));
    }

    private static ResponseEntity<AdminVenueResponse> withEtag(AdminVenueResponse venue) {
        return ResponseEntity.ok().eTag(Versions.etag(venue.version())).body(venue);
    }
}
