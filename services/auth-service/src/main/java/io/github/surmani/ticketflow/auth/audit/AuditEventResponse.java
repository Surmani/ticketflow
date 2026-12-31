package io.github.surmani.ticketflow.auth.audit;

import java.time.Instant;
import java.util.UUID;

/** An audit event as admins see it. */
public record AuditEventResponse(
        UUID id,
        Instant occurredAt,
        AuditEventType type,
        UUID actorUserId,
        UUID targetUserId,
        String emailHash,
        String clientIp,
        String details) {

    static AuditEventResponse of(AuditEvent event) {
        return new AuditEventResponse(
                event.getId(),
                event.getOccurredAt(),
                event.getType(),
                event.getActorUserId(),
                event.getTargetUserId(),
                event.getEmailHash(),
                event.getClientIp(),
                event.getDetails());
    }
}
