package io.github.surmani.ticketflow.auth.verification;

import io.github.surmani.ticketflow.auth.audit.AuditEventType;
import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.mail.VerificationEmailRequested;
import io.github.surmani.ticketflow.auth.security.OpaqueTokens;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues and checks e-mail verification tokens. */
@Service
public class EmailVerificationService {

    private static final Logger LOG = LoggerFactory.getLogger(EmailVerificationService.class);

    private final EmailVerificationTokenRepository tokens;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final Duration tokenValidity;
    private final AuditLog audit;

    EmailVerificationService(
            EmailVerificationTokenRepository tokens,
            UserRepository users,
            ApplicationEventPublisher events,
            Clock clock,
            @Value("${auth.verification.token-validity}") Duration tokenValidity,
            AuditLog audit) {
        this.tokens = tokens;
        this.users = users;
        this.events = events;
        this.clock = clock;
        this.tokenValidity = tokenValidity;
        this.audit = audit;
    }

    /**
     * Issues a new token for a pending account, invalidating the previous ones, and requests the verification e-mail.
     * The e-mail is sent after the surrounding transaction commits.
     */
    @Transactional
    public void issueToken(User user) {
        // Locks the account row, so concurrent requests for the same user cannot leave two valid tokens.
        users.findByIdForUpdate(user.getId()).orElseThrow();
        Instant now = clock.instant();
        tokens.invalidateUnusedTokens(user.getId(), now);
        String token = OpaqueTokens.generate();
        tokens.save(new EmailVerificationToken(user, OpaqueTokens.hash(token), now, now.plus(tokenValidity)));
        events.publishEvent(new VerificationEmailRequested(user.getEmail(), token));
    }

    /**
     * Requests a new verification link for an e-mail. The lookup and the new token happen in the background, so the
     * request takes the same time whether or not the e-mail has a pending account.
     */
    public void resend(String email) {
        events.publishEvent(new VerificationResendRequested(User.normalizeEmail(email)));
    }

    /**
     * Issues a new link if the e-mail belongs to an account that is still pending; does nothing otherwise. Called in
     * the background by {@link VerificationResendListener}.
     */
    @Transactional
    public void resendNow(String email) {
        users.findByEmail(email)
                .filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION)
                .ifPresent(this::issueToken);
    }

    /**
     * Activates the account that owns the token, and uses up the token.
     *
     * @throws InvalidVerificationTokenException if the token is malformed, unknown, expired or already used, or the
     *     account is not pending verification
     */
    @Transactional(noRollbackFor = InvalidVerificationTokenException.class)
    public void verify(String token) {
        if (!OpaqueTokens.hasValidFormat(token)) {
            throw new InvalidVerificationTokenException();
        }
        EmailVerificationToken verification = tokens.findByTokenHashForUpdate(OpaqueTokens.hash(token))
                .orElseThrow(InvalidVerificationTokenException::new);
        Instant now = clock.instant();
        if (!verification.isUsable(now)) {
            throw new InvalidVerificationTokenException();
        }
        verification.markUsed(now);
        User user = verification.getUser();
        if (user.getStatus() != UserStatus.PENDING_VERIFICATION) {
            // A locked or disabled account must not be re-activated by an old link.
            throw new InvalidVerificationTokenException();
        }
        user.changeStatus(UserStatus.ACTIVE);
        LOG.info("E-mail verified: userId={}", user.getId());
        audit.recordBySelf(AuditEventType.EMAIL_VERIFIED, user.getId(), null);
    }
}
