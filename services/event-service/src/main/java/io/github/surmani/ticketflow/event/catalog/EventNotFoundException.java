package io.github.surmani.ticketflow.event.catalog;

/** No event with this id, or it is not visible to the caller (drafts and cancelled events look the same as missing). */
public class EventNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public EventNotFoundException() {
        super("Event not found");
    }
}
