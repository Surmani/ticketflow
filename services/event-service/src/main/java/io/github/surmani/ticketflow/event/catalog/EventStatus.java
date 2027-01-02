package io.github.surmani.ticketflow.event.catalog;

/** Lifecycle of an event. Only {@link #PUBLISHED} events are visible to the public. */
public enum EventStatus {
    /** Being prepared by an admin; not visible to the public. */
    DRAFT,
    /** On sale and visible in the public catalog. */
    PUBLISHED,
    /** Called off; kept for history, not visible to the public. */
    CANCELLED
}
