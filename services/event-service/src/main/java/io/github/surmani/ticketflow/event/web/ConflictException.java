package io.github.surmani.ticketflow.event.web;

/**
 * A request that is valid but cannot be applied to the resource as it is now, answered with {@code 409}. The title and
 * detail are fixed texts written for the client: never put user input or internals in them.
 */
public class ConflictException extends RuntimeException {

    private final String title;

    public ConflictException(String title, String detail) {
        super(detail, null, false, false);
        this.title = title;
    }

    public String title() {
        return title;
    }
}
