package io.github.surmani.ticketflow.auth.session;

import io.github.surmani.ticketflow.auth.audit.AuditEventType;
import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.security.OpaqueTokens;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh tokens with rotation and reuse detection (OAuth 2.0 Security Best Current Practice).
 *
 * <p>Each login starts a family. Every refresh replaces the presented token with a new one in the same family, so a
 * refresh token works only once. If a token that was already replaced is presented again, either the client or an
 * attacker holds a copy: as the two cannot be told apart, the whole family is revoked and the user must log in again.
 */
@Service
public class RefreshTokenService {

    private static final Logger LOG = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository tokens;
    private final Clock clock;
    private final Duration ttl;
    private final AuditLog audit;

    RefreshTokenService(
            RefreshTokenRepository tokens,
            Clock clock,
            @Value("${auth.refresh-token.ttl}") Duration ttl,
            AuditLog audit) {
        this.tokens = tokens;
        this.clock = clock;
        this.ttl = ttl;
        this.audit = audit;
    }

    /** The result of a successful rotation: the account and its new refresh token. */
    public record Rotation(User user, IssuedRefreshToken refreshToken) {}

    /** Starts a new session (family) for a user who just logged in. */
    @Transactional
    public IssuedRefreshToken startSession(User user) {
        return issue(user, UUID.randomUUID(), clock.instant());
    }

    /**
     * Replaces a refresh token with a new one in the same session.
     *
     * @throws InvalidRefreshTokenException if the token cannot be used; a reused token also revokes its whole session
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Rotation rotate(String presentedToken) {
        RefreshToken token = find(presentedToken).orElseThrow(InvalidRefreshTokenException::new);
        Instant now = clock.instant();
        if (token.isRevoked() || token.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }
        if (token.wasReplaced()) {
            tokens.revokeFamily(token.getFamilyId(), now);
            LOG.warn(
                    "Refresh token reuse detected, session revoked: userId={}",
                    token.getUser().getId());
            audit.record(
                    AuditEventType.REFRESH_TOKEN_REUSE_DETECTED, token.getUser().getId(), null);
            throw new InvalidRefreshTokenException();
        }
        User user = token.getUser();
        if (user.getStatus() != UserStatus.ACTIVE) {
            tokens.revokeFamily(token.getFamilyId(), now);
            throw new InvalidRefreshTokenException();
        }
        token.markReplaced(now);
        return new Rotation(user, issue(user, token.getFamilyId(), now));
    }

    /** Ends the session the token belongs to. Does nothing for an unknown token. */
    @Transactional
    public void endSession(String presentedToken) {
        find(presentedToken).ifPresent(token -> {
            tokens.revokeFamily(token.getFamilyId(), clock.instant());
            LOG.info("Session ended: userId={}", token.getUser().getId());
            audit.recordBySelf(AuditEventType.SESSION_ENDED, token.getUser().getId(), null);
        });
    }

    /** Ends every session of a user ("log out from all devices"). */
    @Transactional
    public void endAllSessions(UUID userId) {
        int revoked = tokens.revokeAllOfUser(userId, clock.instant());
        LOG.info("All sessions ended: userId={}, tokensRevoked={}", userId, revoked);
        audit.record(AuditEventType.ALL_SESSIONS_ENDED, userId, "tokensRevoked=" + revoked);
    }

    private Optional<RefreshToken> find(String presentedToken) {
        if (!OpaqueTokens.hasValidFormat(presentedToken)) {
            return Optional.empty();
        }
        return tokens.findByTokenHashForUpdate(OpaqueTokens.hash(presentedToken));
    }

    private IssuedRefreshToken issue(User user, UUID familyId, Instant now) {
        String value = OpaqueTokens.generate();
        tokens.save(new RefreshToken(user, familyId, OpaqueTokens.hash(value), now, now.plus(ttl)));
        return new IssuedRefreshToken(value, ttl);
    }
}
