package io.github.surmani.ticketflow.event.catalog;

import java.util.List;
import org.springframework.data.domain.Page;

/** A page of results with a stable JSON shape (Spring's {@code Page} is not meant to be serialized as is). */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(
                page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
