package io.github.surmani.ticketflow.auth.audit;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Records security events.
 *
 * <p>Events about a user ({@link #record}, {@link #recordBySelf}) join the transaction of the action they describe:
 * they are stored only if the action is, and if the event cannot be stored the action fails too (a change never happens
 * without its audit trail). Events for an e-mail ({@link #recordForEmail}) describe attempts, not changes, so they are
 * stored in their own transaction and never fail the caller.
 *
 * <p>The client IP and the acting user (from the access token) are taken from the current request when there is one.
 * Details are short fixed texts written in the code (such as {@code role=ADMIN}), never user input, passwords, tokens
 * or e-mails.
 */
@Service
public class AuditLog {

    private static final Logger LOG = LoggerFactory.getLogger(AuditLog.class);

    private final AuditEventRepository events;
    private final EmailHasher emailHasher;
    private final Clock clock;
    private final TransactionTemplate separateTransaction;

    AuditLog(
            AuditEventRepository events,
            EmailHasher emailHasher,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.events = events;
        this.emailHasher = emailHasher;
        this.clock = clock;
        this.separateTransaction = new TransactionTemplate(transactionManager);
        this.separateTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Records an event about a user; the actor is the authenticated caller, if any. */
    @Transactional
    public void record(AuditEventType type, UUID targetUserId, String details) {
        events.save(event(type, currentActor(), targetUserId, null, details));
    }

    /**
     * Records an event performed by the user on their own account (for example a login, where nobody is signed in yet).
     */
    @Transactional
    public void recordBySelf(AuditEventType type, UUID userId, String details) {
        events.save(event(type, userId, userId, null, details));
    }

    /**
     * Records an attempt for an e-mail that may or may not have an account (a failed login, a lockout, a reset
     * request). Only an HMAC of the e-mail is stored. Runs in its own transaction, committed before this method
     * returns, and never fails the caller: if the event cannot be stored, an error is logged instead, so an audit
     * outage cannot turn a failed login into a server error or make the reset response differ.
     */
    public void recordForEmail(AuditEventType type, String email, String details) {
        try {
            AuditEvent event = event(type, null, null, emailHasher.hash(email), details);
            separateTransaction.executeWithoutResult(status -> events.saveAndFlush(event));
        } catch (RuntimeException e) {
            LOG.error(
                    "Audit event could not be stored: type={}, error={}",
                    type,
                    e.getClass().getSimpleName());
        }
    }

    private AuditEvent event(AuditEventType type, UUID actor, UUID target, String emailHash, String details) {
        return new AuditEvent(clock.instant(), type, actor, target, emailHash, currentClientIp(), details);
    }

    private static UUID currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            try {
                return UUID.fromString(jwt.getSubject());
            } catch (IllegalArgumentException | NullPointerException e) {
                return null;
            }
        }
        return null;
    }

    /** The client address as Tomcat resolved it (trusted proxies included), or null outside a request. */
    private static String currentClientIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String address = attributes.getRequest().getRemoteAddr();
            return address == null || address.length() > 45 ? null : address;
        }
        return null;
    }
}
