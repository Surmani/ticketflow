package io.github.surmani.ticketflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Starts the whole service against a real PostgreSQL and checks the public endpoints. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestcontainer.class)
class AuthServiceApplicationIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void healthIsUpWithoutDetails() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"status\":\"UP\"}");
        assertThat(mvc.get().uri("/actuator/health")).bodyText().doesNotContain("components");
    }

    @Test
    void sensitiveActuatorEndpointsAreNotExposed() {
        assertThat(mvc.get().uri("/actuator/env")).hasStatus4xxClientError();
        assertThat(mvc.get().uri("/actuator/configprops")).hasStatus4xxClientError();
        assertThat(mvc.get().uri("/actuator/beans")).hasStatus4xxClientError();
    }
}
