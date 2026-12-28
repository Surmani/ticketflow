package io.github.surmani.ticketflow.auth.registration;

import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Registers new accounts without revealing whether an e-mail is already registered.
 *
 * <p>The password is hashed in every case, so a request for an existing e-mail takes about as long as a new
 * registration and cannot be told apart by its response time. The e-mail verification (#13) will notify the owner of an
 * existing account instead of creating a second one.
 */
@Service
public class RegistrationService {

    private static final Logger LOG = LoggerFactory.getLogger(RegistrationService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordHashingLimiter hashingLimiter;

    public RegistrationService(
            UserRepository users, PasswordEncoder passwordEncoder, PasswordHashingLimiter hashingLimiter) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.hashingLimiter = hashingLimiter;
    }

    /**
     * Registers a new account, pending e-mail verification. Does nothing if the e-mail is already registered.
     *
     * @param email the e-mail, in any case
     * @param rawPassword the plain-text password, already checked against the password policy; it is hashed here and
     *     never stored or logged
     * @throws PasswordHashingLimiter.HashingCapacityExceededException if the service is too busy (HTTP 429)
     */
    public void register(String email, String rawPassword) {
        String passwordHash = hashingLimiter.run(() -> passwordEncoder.encode(rawPassword));
        if (users.existsByEmail(email)) {
            LOG.info("Registration ignored: e-mail already registered");
            return;
        }
        try {
            User user = users.saveAndFlush(User.register(email, passwordHash));
            LOG.info("User registered: id={}", user.getId());
        } catch (DataIntegrityViolationException concurrentRegistration) {
            // Another request registered the same e-mail between the check and the insert (unique index).
            LOG.info("Registration ignored: e-mail registered concurrently");
        }
    }
}
