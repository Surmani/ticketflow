package io.github.surmani.ticketflow.event.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class EventSearchTest {

    private static final Instant NOW = Instant.parse("2027-01-10T12:00:00Z");

    @Test
    void normalizesTheCity() {
        assertThat(new EventSearch(null, "  São PAULO ", null, null).city()).isEqualTo("são paulo");
        assertThat(new EventSearch(null, "   ", null, null).city()).isNull();
    }

    @Test
    void theRangeMustMoveForward() {
        assertThatThrownBy(() -> new EventSearch(null, null, NOW, NOW)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new EventSearch(null, null, NOW.plusSeconds(1), NOW))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void defaultFromOnlyWhenTheClientGaveNoneAndTheRangeAllowsIt() {
        assertThat(EventSearch.none().withFromIfMissing(NOW).from()).isEqualTo(NOW);
        Instant earlier = NOW.minusSeconds(60);
        assertThat(new EventSearch(null, null, earlier, null)
                        .withFromIfMissing(NOW)
                        .from())
                .isEqualTo(earlier);
        EventSearch past = new EventSearch(null, null, null, NOW.minusSeconds(60));
        assertThat(past.withFromIfMissing(NOW)).isSameAs(past);
        assertThat(new EventSearch(null, null, null, NOW.plusSeconds(60))
                        .withFromIfMissing(NOW)
                        .from())
                .isEqualTo(NOW);
    }
}
