package io.github.surmani.ticketflow.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

class ApiCorsTest {

    @Test
    void keepsExactOriginsTrimmedAndDropsEmptyEntries() {
        assertThat(ApiCors.exactOrigins(List.of(" https://tickets.example.com ", "http://localhost:4200", ""), "x"))
                .containsExactly("https://tickets.example.com", "http://localhost:4200");
        assertThat(ApiCors.exactOrigins(null, "x")).isEmpty();
    }

    @Test
    void refusesWildcardsAndNonOriginsNamingTheProperty() {
        for (String origin :
                List.of("*", "https://*.example.com", "null", "tickets.example.com", "https://a.com/path")) {
            assertThatThrownBy(() -> ApiCors.exactOrigins(List.of(origin), "event.cors.allowed-origins"))
                    .as(origin)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("event.cors.allowed-origins");
        }
    }

    @Test
    void sourceAllowsOnlyTheGivenOriginsAndMethodsWithoutCredentials() {
        CorsConfiguration cors = ApiCors.source(List.of("http://localhost:4200"), List.of("GET"))
                .getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/events"));

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins()).containsExactly("http://localhost:4200");
        assertThat(cors.getAllowedMethods()).containsExactly("GET");
        assertThat(cors.getAllowedHeaders()).containsExactly("Authorization", "Content-Type");
        assertThat(cors.getAllowCredentials()).isFalse();
        assertThat(cors.checkOrigin("https://evil.example")).isNull();
    }
}
