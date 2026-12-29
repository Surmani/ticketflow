package io.github.surmani.ticketflow.auth.ratelimit;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Sends real HTTP requests to the running server. X-Forwarded-For is handled by Tomcat, which MockMvc bypasses, so
 * these tests need a real port.
 */
final class ClientIpOverHttp {

    private final HttpClient client = HttpClient.newHttpClient();
    private final int port;

    ClientIpOverHttp(int port) {
        this.port = port;
    }

    int loginStatus(String forwardedFor) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"email\":\"nobody@example.com\",\"password\":\"violet-tram-orbit-78\"}"))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
