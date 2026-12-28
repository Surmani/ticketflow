package io.github.surmani.ticketflow.auth.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;

import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter.HashingCapacityExceededException;
import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** When every password hashing slot is busy, registration answers 429 with Retry-After. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
class RegistrationBusyIT {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private RegistrationService registrationService;

    @Test
    void busyHashingReturns429WithRetryAfter() {
        doThrow(new HashingCapacityExceededException())
                .when(registrationService)
                .register(anyString(), anyString());

        assertThat(mvc.post()
                        .uri("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"lucas@example.com\",\"password\":\"violet-tram-orbit-77\"}"))
                .hasStatus(429)
                .hasHeader("Retry-After", "5")
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText()
                .doesNotContain("violet");
    }
}
