package io.github.surmani.ticketflow.event.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.ErrorResponseException;

class VersionsTest {

    @Test
    void roundTripsTheEtag() {
        assertThat(Versions.etag(7)).isEqualTo("\"7\"");
        assertThat(Versions.fromIfMatch(" \"7\" ")).isEqualTo(7);
        assertThat(Versions.fromIfMatch(Versions.etag(Long.MAX_VALUE))).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void missingIsPreconditionRequiredAndGarbageIsBadRequest() {
        assertStatus(null, 428);
        assertStatus("  ", 428);
        assertStatus("*", 428);
        assertStatus("W/\"7\"", 412);
        for (String bad : new String[] {"7", "\"\"", "\"7", "\"-7\"", "\"1e3\"", "\"" + "9".repeat(25) + "\""}) {
            assertStatus(bad, 400);
        }
    }

    @Test
    void outdatedVersionIsPreconditionFailed() {
        Versions.requireCurrent(3, 3);
        assertThatThrownBy(() -> Versions.requireCurrent(4, 3))
                .isInstanceOfSatisfying(
                        ErrorResponseException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(412));
    }

    private static void assertStatus(String ifMatch, int status) {
        assertThatThrownBy(() -> Versions.fromIfMatch(ifMatch))
                .as(String.valueOf(ifMatch))
                .isInstanceOfSatisfying(
                        ErrorResponseException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(status));
    }
}
