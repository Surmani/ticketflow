package io.github.surmani.ticketflow.event.venue;

import io.github.surmani.ticketflow.event.web.TextRules;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A venue to create or update. Text is trimmed and refuses control characters (see {@link TextRules}). */
public record VenueRequest(
        @NotBlank @Size(max = 200) @Pattern(regexp = TextRules.SINGLE_LINE)
        String name,

        @NotBlank @Size(max = 100) @Pattern(regexp = TextRules.SINGLE_LINE)
        String city,

        @NotBlank @Size(max = 300) @Pattern(regexp = TextRules.SINGLE_LINE)
        String address,

        @Min(1) @Max(200_000) int capacity) {

    public VenueRequest {
        name = name == null ? null : name.strip();
        city = city == null ? null : city.strip();
        address = address == null ? null : address.strip();
    }
}
