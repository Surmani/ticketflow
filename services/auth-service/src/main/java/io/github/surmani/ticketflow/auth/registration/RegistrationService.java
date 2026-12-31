package io.github.surmani.ticketflow.auth.registration;

import io.github.surmani.ticketflow.auth.audit.AuditEventType;
import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.mail.SignUpAttemptNoticeRequested;
import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.verification.EmailVerificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Registers new accounts without revealing whether an e-mail is already registered.
 *
 * <p>The password is hashed in every case, so a request for an existing e-mail takes about as long as a new
 * registration and cannot be told apart by its response time. A new account gets a verification e-mail; the owner of an
 * existing account gets a notice instead. Both e-mails are sent in the background, after the transaction commits.
 */
@Service
public class RegistrationService {

    private static final Logger LOG = LoggerFactory.getLogger(RegistrationService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordHashingLimiter hashingLimiter;
    private final EmailVerificationService verificationService;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final AuditLog audit;

    public RegistrationService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            PasswordHashingLimiter hashingLimiter,
            EmailVerificationService verificationService,
            ApplicationEventPublisher events,
            TransactionTemplate transaction,
            AuditLog audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.hashingLimiter = hashingLimiter;
        this.verificationService = verificationService;
        this.events = events;
        this.transaction = transaction;
        this.audit = audit;
    }

    /**
     * Registers a new account, pending e-mail verification. If the e-mail is already registered, only notifies its
     * owner.
     *
     * @param email the e-mail, in any case
     * @param rawPassword the plain-text password, already checked against the password policy; it is hashed here and
     *     never stored or logged
     * @throws PasswordHashingLimiter.HashingCapacityExceededException if the service is too busy (HTTP 429)
     */
    public void register(String email, String rawPassword) {
        // Hashed outside the transaction, so no database connection is held during the expensive hash.
        String passwordHash = hashingLimiter.run(() -> passwordEncoder.encode(rawPassword));
        try {
            transaction.executeWithoutResult(status -> {
                if (users.existsByEmail(email)) {
                    events.publishEvent(new SignUpAttemptNoticeRequested(User.normalizeEmail(email)));
                    LOG.info("Registration ignored: e-mail already registered");
                    return;
                }
                User user = users.saveAndFlush(User.register(email, passwordHash));
                verificationService.issueToken(user);
                LOG.info("User registered: id={}", user.getId());
                audit.recordBySelf(AuditEventType.USER_REGISTERED, user.getId(), null);
            });
        } catch (DataIntegrityViolationException concurrentRegistration) {
            // Another request registered the same e-mail between the check and the insert (unique index).
            // The transaction was rolled back, so no verification e-mail is sent for it.
            LOG.info("Registration ignored: e-mail registered concurrently");
        }
    }
}
