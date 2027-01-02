package io.github.surmani.ticketflow.event.catalog;

import io.github.surmani.ticketflow.event.venue.Venue;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/**
 * An event in the catalog, at a venue. Created as a draft; only published events are visible to the public. The rules
 * for changing the status are in {@link EventAdminService}.
 */
@Entity
@Table(name = "events")
public class Event {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 4000)
    private String description;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EventCategory category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Optimistic locking: two admins editing the same event cannot silently overwrite each other. */
    @Version
    private long version;

    /** Required by JPA. */
    protected Event() {}

    private Event(Instant now) {
        this.status = EventStatus.DRAFT;
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    /** A new event, as a draft. */
    public static Event draft(
            String name, String description, Instant startsAt, EventCategory category, Venue venue, Instant now) {
        Event event = new Event(now);
        event.change(name, description, startsAt, category, venue, now);
        return event;
    }

    public void change(
            String name, String description, Instant startsAt, EventCategory category, Venue venue, Instant now) {
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.category = Objects.requireNonNull(category, "category");
        this.venue = Objects.requireNonNull(venue, "venue");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void publish(Instant now) {
        this.status = EventStatus.PUBLISHED;
        this.updatedAt = now;
    }

    public void cancel(Instant now) {
        this.status = EventStatus.CANCELLED;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public EventCategory getCategory() {
        return category;
    }

    public Venue getVenue() {
        return venue;
    }

    public EventStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    @Override
    public String toString() {
        return "Event{id=" + id + ", status=" + status + '}';
    }
}
