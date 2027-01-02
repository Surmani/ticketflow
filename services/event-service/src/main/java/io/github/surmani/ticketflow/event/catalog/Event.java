package io.github.surmani.ticketflow.event.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** An event in the catalog. Created as a draft; only published events are visible to the public. */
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
    @Column(nullable = false, length = 20)
    private EventStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Optimistic locking: two admins editing the same event cannot silently overwrite each other. */
    @Version
    private long version;

    /** Required by JPA. */
    protected Event() {}

    private Event(String name, String description, Instant startsAt, Instant now) {
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.status = EventStatus.DRAFT;
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    /** A new event, as a draft. */
    public static Event draft(String name, String description, Instant startsAt, Instant now) {
        return new Event(name, description, startsAt, now);
    }

    public void publish() {
        this.status = EventStatus.PUBLISHED;
    }

    public void cancel() {
        this.status = EventStatus.CANCELLED;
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

    public EventStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "Event{id=" + id + ", status=" + status + '}';
    }
}
