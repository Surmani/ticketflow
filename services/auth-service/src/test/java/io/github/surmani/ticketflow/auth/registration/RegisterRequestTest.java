package io.github.surmani.ticketflow.auth.registration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RegisterRequestTest {

    @Test
    void toStringNeverExposesPasswordOrEmail() {
        RegisterRequest request = new RegisterRequest("lucas@example.com", "violet-tram-orbit-77");

        assertThat(request.toString()).doesNotContain("violet").doesNotContain("lucas@example.com");
    }
}
