package io.github.surmani.ticketflow.auth.admin;

import io.github.surmani.ticketflow.auth.audit.AuditEventType;
import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.security.PasswordPolicy;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the first admin account at startup, from the environment.
 *
 * <p>It only ever creates: if the e-mail is already registered, nothing is changed. In particular an existing account
 * is never promoted to admin, since anyone could have registered that e-mail before. The password must follow the
 * normal password policy, or the service refuses to start.
 */
@Component
@EnableConfigurationProperties(AdminSeedProperties.class)
class AdminSeeder implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdminSeeder.class);

    private final AdminSeedProperties seed;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final TransactionTemplate transaction;
    private final AuditLog audit;

    AdminSeeder(
            AdminSeedProperties seed,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            PasswordPolicy passwordPolicy,
            TransactionTemplate transaction,
            AuditLog audit) {
        this.seed = seed;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.transaction = transaction;
        this.audit = audit;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedAdmin();
    }

    /** Returns true if an admin account was created. */
    boolean seedAdmin() {
        if (!seed.isConfigured()) {
            return false;
        }
        passwordPolicy.violation(seed.password()).ifPresent(violation -> {
            throw new IllegalStateException("ADMIN_SEED_PASSWORD does not follow the password policy: " + violation);
        });
        if (users.existsByEmail(seed.email())) {
            LOG.info("Admin seed skipped: the e-mail is already registered (existing accounts are never changed)");
            return false;
        }
        String passwordHash = passwordEncoder.encode(seed.password());
        try {
            User admin = transaction.execute(status -> {
                User user = User.register(seed.email(), passwordHash);
                user.changeStatus(UserStatus.ACTIVE);
                user.grantRole(Role.ADMIN);
                User saved = users.saveAndFlush(user);
                audit.record(AuditEventType.ADMIN_SEEDED, saved.getId(), null);
                return saved;
            });
            LOG.warn(
                    "Admin account created: userId={}. Remove ADMIN_SEED_PASSWORD from the environment now.",
                    admin.getId());
            return true;
        } catch (DataIntegrityViolationException concurrentSeed) {
            // Another instance created it at the same time.
            LOG.info("Admin seed skipped: created concurrently by another instance");
            return false;
        }
    }
}
