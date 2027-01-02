package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.web.TextRules;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** An event to create or update. Text is trimmed and refuses control characters (see {@link TextRules}). */
public record EventRequest(
        @NotBlank @Size(max = 200) @Pattern(regexp = TextRules.SINGLE_LINE)
        String name,

        @Size(max = 4000) @Pattern(regexp = TextRules.MULTI_LINE)
        String description,

        @NotNull @Future Instant startsAt,
        @NotNull EventCategory category,
        @NotNull UUID venueId) {

    public EventRequest {
        name = name == null ? null : name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
    }
}
