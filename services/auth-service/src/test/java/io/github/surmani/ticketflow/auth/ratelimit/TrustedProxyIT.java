package io.github.surmani.ticketflow.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.MailpitTestcontainer;
import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import io.github.surmani.ticketflow.auth.support.RedisTestcontainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Behind a trusted proxy, each client counts by its forwarded address, not by the proxy's. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "auth.jwt.ephemeral-key=true",
            "auth.rate-limit.login-per-ip.requests=2",
            "server.forward-headers-strategy=native",
            // The test client connects from the loopback address, which plays the gateway here.
            "server.tomcat.remoteip.internal-proxies=127\\\\.0\\\\.0\\\\.1|0:0:0:0:0:0:0:1"
        })
@Import({PostgresTestcontainer.class, MailpitTestcontainer.class, RedisTestcontainer.class})
class TrustedProxyIT {

    @LocalServerPort
    private int port;

    @Test
    void clientsBehindTheProxyHaveSeparateLimits() throws Exception {
        ClientIpOverHttp http = new ClientIpOverHttp(port);

        assertThat(http.loginStatus("198.51.100.1")).isEqualTo(401);
        assertThat(http.loginStatus("198.51.100.1")).isEqualTo(401);
        assertThat(http.loginStatus("198.51.100.1")).isEqualTo(429);

        assertThat(http.loginStatus("198.51.100.2")).as("another client").isEqualTo(401);
    }
}
