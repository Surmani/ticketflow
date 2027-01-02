package io.github.surmani.ticketflow.event.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;

class SortParameterTest {

    private static final Set<String> ALLOWED = Set.of("name", "startsAt");

    @Test
    void defaultsAndAlwaysEndsWithId() {
        assertThat(SortParameter.parse(null, ALLOWED, "startsAt")).isEqualTo(Sort.by("startsAt", "id"));
        assertThat(SortParameter.parse(" ", ALLOWED, "startsAt")).isEqualTo(Sort.by("startsAt", "id"));
        assertThat(SortParameter.parse("name", ALLOWED, "startsAt")).isEqualTo(Sort.by("name", "id"));
        assertThat(SortParameter.parse(" name , DESC ", ALLOWED, "startsAt"))
                .isEqualTo(Sort.by(Sort.Direction.DESC, "name").and(Sort.by("id")));
        assertThat(SortParameter.parse("startsAt,asc", ALLOWED, "name")).isEqualTo(Sort.by("startsAt", "id"));
    }

    @Test
    void refusesAnythingElse() {
        for (String raw :
                new String[] {"id", "status", "name,up", "name,asc,desc", "name;drop table", ",asc", "Name"}) {
            assertThatThrownBy(() -> SortParameter.parse(raw, ALLOWED, "name"))
                    .as(raw)
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("[name, startsAt]")
                    .hasMessageNotContaining(raw.equals("Name") ? "Name" : "drop");
        }
    }
}
