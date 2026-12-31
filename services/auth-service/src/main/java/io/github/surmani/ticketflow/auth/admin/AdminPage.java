package io.github.surmani.ticketflow.auth.admin;

import java.util.List;
import org.springframework.data.domain.Page;

/** A page of results with a stable JSON shape (Spring's {@code Page} is not meant to be serialized as is). */
public record AdminPage<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    public static <T> AdminPage<T> of(Page<T> page) {
        return new AdminPage<>(
                page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
