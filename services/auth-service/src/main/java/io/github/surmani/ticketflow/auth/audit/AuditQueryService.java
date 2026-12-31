package io.github.surmani.ticketflow.auth.audit;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Searches the audit log. Admins only. */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class AuditQueryService {

    private final AuditEventRepository events;
    private final EmailHasher emailHasher;

    AuditQueryService(AuditEventRepository events, EmailHasher emailHasher) {
        this.events = events;
        this.emailHasher = emailHasher;
    }

    /**
     * Events matching every given filter (null filters are ignored), newest first.
     *
     * @param userId events where the user is the actor or the target
     * @param email events for this e-mail (matched by its HMAC)
     */
    @Transactional(readOnly = true)
    public Page<AuditEventResponse> search(
            UUID userId, String email, AuditEventType type, Instant from, Instant to, Pageable pageable) {
        Specification<AuditEvent> spec = Specification.unrestricted();
        if (userId != null) {
            spec = spec.and((root, query, cb) ->
                    cb.or(cb.equal(root.get("actorUserId"), userId), cb.equal(root.get("targetUserId"), userId)));
        }
        if (email != null && !email.isBlank()) {
            String hash = emailHasher.hash(email);
            spec = spec.and((root, query, cb) -> cb.equal(root.get("emailHash"), hash));
        }
        if (type != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("occurredAt"), to));
        }
        return events.findAll(spec, pageable).map(AuditEventResponse::of);
    }
}
