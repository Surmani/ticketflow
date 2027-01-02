package io.github.surmani.ticketflow.event.catalog;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Filters for listing events. Every value is bound as a query parameter by the Criteria API: nothing from the request
 * is concatenated into a query.
 *
 * @param category only this category
 * @param city only events at venues in this city (case-insensitive)
 * @param from events starting at or after this instant
 * @param to events starting before this instant
 */
public record EventSearch(EventCategory category, String city, Instant from, Instant to) {

    public EventSearch {
        city = city == null || city.isBlank() ? null : city.strip().toLowerCase(Locale.ROOT);
        if (from != null && to != null && !from.isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be before to.");
        }
    }

    /** No filters. */
    public static EventSearch none() {
        return new EventSearch(null, null, null, null);
    }

    /**
     * Starts the range at {@code defaultFrom} when the client gave no {@code from}. A range that ends before it (the
     * client asked only for past events) is kept as it is.
     */
    EventSearch withFromIfMissing(Instant defaultFrom) {
        if (from != null || (to != null && !defaultFrom.isBefore(to))) {
            return this;
        }
        return new EventSearch(category, city, defaultFrom, to);
    }

    Specification<Event> withStatus(EventStatus status) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            if (category != null) {
                conditions.add(cb.equal(root.get("category"), category));
            }
            if (city != null) {
                conditions.add(cb.equal(cb.lower(root.join("venue").get("city")), city));
            }
            if (from != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("startsAt"), from));
            }
            if (to != null) {
                conditions.add(cb.lessThan(root.get("startsAt"), to));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
