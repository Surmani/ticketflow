package io.github.surmani.ticketflow.auth.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

/** One security event. Immutable: the table is append-only (a database trigger refuses updates). */
@Entity
@Immutable
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 40)
    private AuditEventType type;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "target_user_id", updatable = false)
    private UUID targetUserId;

    @Column(name = "email_hash", updatable = false, length = 64)
    private String emailHash;

    @Column(name = "client_ip", updatable = false, length = 45)
    private String clientIp;

    @Column(name = "details", updatable = false, length = 200)
    private String details;

    /** Required by JPA. */
    protected AuditEvent() {}

    AuditEvent(
            Instant occurredAt,
            AuditEventType type,
            UUID actorUserId,
            UUID targetUserId,
            String emailHash,
            String clientIp,
            String details) {
        this.occurredAt = occurredAt;
        this.type = type;
        this.actorUserId = actorUserId;
        this.targetUserId = targetUserId;
        this.emailHash = emailHash;
        this.clientIp = clientIp;
        this.details = details;
    }

    public UUID getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public AuditEventType getType() {
        return type;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public UUID getTargetUserId() {
        return targetUserId;
    }

    public String getEmailHash() {
        return emailHash;
    }

    public String getClientIp() {
        return clientIp;
    }

    public String getDetails() {
        return details;
    }

    @Override
    public String toString() {
        return "AuditEvent{id=" + id + ", type=" + type + ", occurredAt=" + occurredAt + '}';
    }
}
