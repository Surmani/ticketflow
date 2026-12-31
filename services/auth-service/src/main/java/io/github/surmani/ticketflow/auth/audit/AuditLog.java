package io.github.surmani.ticketflow.auth.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Records security events.
 *
 * <p>An event joins the transaction of the action it describes, so it is stored only if the action is: a rolled-back
 * admin change leaves no event behind. The client IP and the acting user (from the access token) are taken from the
 * current request when there is one. Details are short fixed texts written in the code (such as {@code role=ADMIN}),
 * never user input, passwords, tokens or e-mails.
 */
@Service
public class AuditLog {

    private static final Logger LOG = LoggerFactory.getLogger(AuditLog.class);

    private final AuditEventRepository events;
    private final Clock clock;

    AuditLog(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    /** Records an event about a user; the actor is the authenticated caller, if any. */
    @Transactional
    public void record(AuditEventType type, UUID targetUserId, String details) {
        save(type, currentActor(), targetUserId, null, details);
    }

    /**
     * Records an event performed by the user on their own account (for example a login, where nobody is signed in yet).
     */
    @Transactional
    public void recordBySelf(AuditEventType type, UUID userId, String details) {
        save(type, userId, userId, null, details);
    }

    /**
     * Records an event for an e-mail that may or may not have an account (a failed login, a lockout). Only a hash of
     * the e-mail is stored. Never fails the caller: if the event cannot be stored, an error is logged instead.
     */
    @Transactional
    public void recordForEmail(AuditEventType type, String email, String details) {
        try {
            save(type, null, null, hashEmail(email), details);
        } catch (RuntimeException e) {
            LOG.error(
                    "Audit event could not be stored: type={}, error={}",
                    type,
                    e.getClass().getSimpleName());
        }
    }

    private void save(AuditEventType type, UUID actor, UUID target, String emailHash, String details) {
        events.save(new AuditEvent(clock.instant(), type, actor, target, emailHash, currentClientIp(), details));
    }

    /** SHA-256 of the normalized e-mail, the same for any spelling of it, so events for one e-mail can be grouped. */
    public static String hashEmail(String email) {
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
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
