package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class CorsPropertiesTest {

    @Test
    void acceptsExactOrigins() {
        assertThat(new CorsProperties(List.of(" https://tickets.example.com ", "http://localhost:4200", ""))
                        .allowedOrigins())
                .containsExactly("https://tickets.example.com", "http://localhost:4200");
        assertThat(new CorsProperties(null).allowedOrigins()).isEmpty();
    }

    @Test
    void refusesWildcardsAndNonOrigins() {
        for (String origin :
                List.of("*", "https://*.example.com", "null", "tickets.example.com", "https://a.com/path")) {
            assertThatThrownBy(() -> new CorsProperties(List.of(origin)))
                    .as(origin)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
