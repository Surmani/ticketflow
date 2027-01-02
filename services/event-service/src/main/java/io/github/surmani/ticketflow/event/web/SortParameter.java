package io.github.surmani.ticketflow.event.web;

import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Parses a {@code sort} query parameter such as {@code startsAt} or {@code name,desc}.
 *
 * <p>Only the properties a resource lists are accepted: clients cannot sort by internal or unindexed columns, and the
 * raw value never reaches a query. {@code id} is always added last, so paging is stable when values tie.
 */
public final class SortParameter {

    private SortParameter() {}

    public static Sort parse(String raw, Set<String> allowed, String defaultProperty) {
        if (raw == null || raw.isBlank()) {
            return Sort.by(defaultProperty).and(Sort.by("id"));
        }
        String[] parts = raw.split(",", -1);
        String property = parts[0].trim();
        if (parts.length > 2 || !allowed.contains(property)) {
            throw invalid(allowed);
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            direction = switch (parts[1].trim().toLowerCase(Locale.ROOT)) {
                case "asc" -> Sort.Direction.ASC;
                case "desc" -> Sort.Direction.DESC;
                default -> throw invalid(allowed);
            };
        }
        return Sort.by(direction, property).and(Sort.by("id"));
    }

    private static ResponseStatusException invalid(Set<String> allowed) {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid sort. Use one of " + allowed.stream().sorted().toList()
                        + ", optionally followed by ,asc or ,desc.");
    }
}
