package io.github.surmani.ticketflow.auth.support;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.testcontainers.containers.GenericContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads e-mails caught by Mailpit through its HTTP API. */
public class Mailpit {

    private final GenericContainer<?> container;
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    Mailpit(GenericContainer<?> container) {
        this.container = container;
    }

    /** A caught e-mail. */
    public record Message(String subject, String text) {}

    /** All e-mails sent to an address, oldest first. */
    public List<Message> messagesTo(String email) {
        JsonNode search =
                get("/api/v1/search?query=" + URLEncoder.encode("to:\"" + email + "\"", StandardCharsets.UTF_8));
        List<Message> messages = new ArrayList<>();
        for (JsonNode summary : search.get("messages")) {
            JsonNode message = get("/api/v1/message/" + summary.get("ID").asString());
            messages.add(new Message(
                    message.get("Subject").asString(), message.get("Text").asString()));
        }
        return messages.reversed();
    }

    /** Deletes every caught e-mail. */
    public void clear() {
        send(HttpRequest.newBuilder(uri("/api/v1/messages")).DELETE().build());
    }

    private JsonNode get(String path) {
        return json.readTree(send(HttpRequest.newBuilder(uri(path)).GET().build()));
    }

    private URI uri(String path) {
        return URI.create(
                "http://" + container.getHost() + ":" + container.getMappedPort(MailpitTestcontainer.API_PORT) + path);
    }

    private String send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300) {
                throw new IllegalStateException("Mailpit returned " + response.statusCode());
            }
            return response.body();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Mailpit is not reachable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while calling Mailpit", e);
        }
    }
}
