package io.github.surmani.ticketflow.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.MailpitTestcontainer;
import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import io.github.surmani.ticketflow.auth.support.RedisTestcontainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** With the default configuration, a forged X-Forwarded-For does not give a client a fresh limit. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"auth.jwt.ephemeral-key=true", "auth.rate-limit.login-per-ip.requests=2"})
@Import({PostgresTestcontainer.class, MailpitTestcontainer.class, RedisTestcontainer.class})
class UntrustedForwardedHeaderIT {

    @LocalServerPort
    private int port;

    @Test
    void forgedForwardedForIsIgnored() throws Exception {
        ClientIpOverHttp http = new ClientIpOverHttp(port);

        assertThat(http.loginStatus("198.51.100.1")).isEqualTo(401);
        assertThat(http.loginStatus("198.51.100.2")).isEqualTo(401);

        assertThat(http.loginStatus("198.51.100.3")).isEqualTo(429);
    }
}
