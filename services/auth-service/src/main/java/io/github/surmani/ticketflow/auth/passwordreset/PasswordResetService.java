package io.github.surmani.ticketflow.auth.passwordreset;

import io.github.surmani.ticketflow.auth.audit.AuditEventType;
import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.mail.PasswordChangedNoticeRequested;
import io.github.surmani.ticketflow.auth.mail.PasswordResetEmailRequested;
import io.github.surmani.ticketflow.auth.security.OpaqueTokens;
import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter;
import io.github.surmani.ticketflow.auth.session.RefreshTokenService;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Password reset by e-mail.
 *
 * <p>Only active accounts get a link: a pending account verifies its e-mail first, and a locked or disabled account
 * must not be reopened through a reset. The answer to the client is the same in every case.
 */
@Service
public class PasswordResetService {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetService.class);

    private final PasswordResetTokenRepository tokens;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordHashingLimiter hashingLimiter;
    private final RefreshTokenService refreshTokens;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final Duration tokenValidity;
    private final AuditLog audit;

    PasswordResetService(
            PasswordResetTokenRepository tokens,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            PasswordHashingLimiter hashingLimiter,
            RefreshTokenService refreshTokens,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            Clock clock,
            @Value("${auth.password-reset.token-validity}") Duration tokenValidity,
            AuditLog audit) {
        this.tokens = tokens;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.hashingLimiter = hashingLimiter;
        this.refreshTokens = refreshTokens;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
        this.tokenValidity = tokenValidity;
        this.audit = audit;
    }

    /** Requests a reset link. Returns at once; the lookup and the e-mail happen in the background. */
    public void requestReset(String email) {
        // Recorded for the e-mail (hash only) in the request thread, so the client IP is known and the response
        // stays the same whether or not an account exists.
        audit.recordForEmail(AuditEventType.PASSWORD_RESET_REQUESTED, email, null);
        events.publishEvent(new PasswordResetRequested(User.normalizeEmail(email)));
    }

    /**
     * Sends a new reset link if the e-mail belongs to an active account, invalidating the previous links; does nothing
     * otherwise. Called in the background by {@link PasswordResetListener}.
     */
    @Transactional
    public void sendLinkNow(String email) {
        users.findByEmail(email)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .ifPresent(user -> {
                    // Locks the account row, so concurrent requests cannot leave two valid links.
                    users.findByIdForUpdate(user.getId()).orElseThrow();
                    Instant now = clock.instant();
                    tokens.invalidateUnusedTokens(user.getId(), now);
                    String token = OpaqueTokens.generate();
                    tokens.save(new PasswordResetToken(user, OpaqueTokens.hash(token), now, now.plus(tokenValidity)));
                    events.publishEvent(new PasswordResetEmailRequested(user.getEmail(), token, tokenValidity));
                    LOG.info("Password reset link issued: userId={}", user.getId());
                });
    }

    /**
     * Sets a new password with a reset token, uses up the token, and ends every session of the account.
     *
     * @throws InvalidPasswordResetTokenException if the token cannot be used or the account is not active
     * @throws PasswordHashingLimiter.HashingCapacityExceededException if the service is too busy (HTTP 429)
     */
    public void resetPassword(String token, String newPassword) {
        if (!OpaqueTokens.hasValidFormat(token)) {
            throw new InvalidPasswordResetTokenException();
        }
        String tokenHash = OpaqueTokens.hash(token);
        // Cheap check first, so an invalid token never costs an Argon2id hash.
        transaction.executeWithoutResult(status ->
                requireUsable(tokens.findByTokenHash(tokenHash).orElseThrow(InvalidPasswordResetTokenException::new)));
        // Hashed outside the transaction, so no database connection is held during the expensive hash.
        String newHash = hashingLimiter.run(() -> passwordEncoder.encode(newPassword));
        transaction.executeWithoutResult(status -> {
            PasswordResetToken reset =
                    tokens.findByTokenHashForUpdate(tokenHash).orElseThrow(InvalidPasswordResetTokenException::new);
            requireUsable(reset);
            Instant now = clock.instant();
            User user = reset.getUser();
            if (user.getStatus() != UserStatus.ACTIVE) {
                throw new InvalidPasswordResetTokenException();
            }
            reset.markUsed(now);
            tokens.invalidateUnusedTokens(user.getId(), now);
            user = users.findById(user.getId()).orElseThrow(InvalidPasswordResetTokenException::new);
            user.changePasswordHash(newHash);
            refreshTokens.endAllSessions(user.getId());
            events.publishEvent(new PasswordChangedNoticeRequested(user.getEmail()));
            LOG.info("Password reset: userId={}", user.getId());
            audit.recordBySelf(AuditEventType.PASSWORD_CHANGED, user.getId(), "via=RESET_LINK");
        });
    }

    private void requireUsable(PasswordResetToken reset) {
        if (!reset.isUsable(clock.instant())) {
            throw new InvalidPasswordResetTokenException();
        }
    }
}
