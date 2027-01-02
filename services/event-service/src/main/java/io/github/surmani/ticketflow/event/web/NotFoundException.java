package io.github.surmani.ticketflow.event.web;

/** A resource that does not exist, or that the caller may not see (reported the same way, so nothing leaks). */
public class NotFoundException extends RuntimeException {

    private final String title;

    public NotFoundException(String title) {
        super(title, null, false, false);
        this.title = title;
    }

    public String title() {
        return title;
    }
}
