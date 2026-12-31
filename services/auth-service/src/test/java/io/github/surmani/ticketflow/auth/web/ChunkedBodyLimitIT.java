package io.github.surmani.ticketflow.auth.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.surmani.ticketflow.auth.support.MailpitTestcontainer;
import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import io.github.surmani.ticketflow.auth.support.RedisTestcontainer;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** A body sent without a declared length (chunked) over real HTTP: counted while Jackson reads it. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "auth.jwt.ephemeral-key=true")
@Import({PostgresTestcontainer.class, MailpitTestcontainer.class, RedisTestcontainer.class})
class ChunkedBodyLimitIT {

    @LocalServerPort
    private int port;

    @Test
    void chunkedValidJsonOverTheLimitGets413() throws Exception {
        String body = "{\"email\":\"" + "a".repeat(40_000) + "@example.com\",\"password\":\"x\"}";

        HttpResponse<String> response = sendChunked(body);

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).contains("Payload too large");
    }

    @Test
    void chunkedBodyUnderTheLimitIsParsed() throws Exception {
        HttpResponse<String> response = sendChunked("{\"email\":\"\",\"password\":\"\"}");

        assertThat(response.statusCode())
                .as("validation error, so the body was read")
                .isEqualTo(400);
        assertThat(response.body()).contains("Invalid request");
    }

    private HttpResponse<String> sendChunked(String body) throws Exception {
        // ofInputStream has no known length, so the client sends Transfer-Encoding: chunked.
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(
                        () -> new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8))))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
