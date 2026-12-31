package io.github.surmani.ticketflow.auth.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.security.PasswordPolicy;
import io.github.surmani.ticketflow.auth.support.AuthServiceIntegrationTest;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** The first admin account, seeded at startup from (test) environment values. */
@AuthServiceIntegrationTest
@TestPropertySource(
        properties = {"auth.admin-seed.email=Root@Example.com", "auth.admin-seed.password=granite cello meadow 58"})
@ExtendWith(OutputCaptureExtension.class)
class AdminSeederIT {

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PasswordPolicy passwordPolicy;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private AdminSeeder seeder;

    @Autowired
    private AuditLog audit;

    @Test
    void createsAnActiveAdminAtStartupAndNeverChangesItAgain(CapturedOutput output) {
        User admin = users.findByEmail("root@example.com").orElseThrow();
        assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(admin.getRoles()).contains(Role.ADMIN);
        assertThat(passwordEncoder.matches("granite cello meadow 58", admin.getPasswordHash()))
                .isTrue();

        assertThat(seeder.seedAdmin()).as("idempotent").isFalse();
        assertThat(output.getAll()).doesNotContain("granite cello meadow 58");
    }

    @Test
    void existingAccountIsNeverPromoted() {
        users.findByEmail("root@example.com").ifPresent(users::delete);
        users.saveAndFlush(User.register("root@example.com", passwordEncoder.encode("someone else 1234")));

        assertThat(seeder.seedAdmin()).isFalse();

        assertThat(users.findByEmail("root@example.com").orElseThrow().getRoles())
                .containsExactly(Role.CUSTOMER);
    }

    @Test
    void weakSeedPasswordRefusesToStartWithoutPrintingIt() {
        AdminSeeder weak = new AdminSeeder(
                new AdminSeedProperties("other@example.com", "password1234"),
                users,
                passwordEncoder,
                passwordPolicy,
                transaction,
                audit);

        assertThatThrownBy(weak::seedAdmin)
                .hasMessageContaining("ADMIN_SEED_PASSWORD")
                .hasMessageNotContaining("password1234");
    }

    @Test
    void doesNothingWhenNotConfigured() {
        AdminSeeder unset = new AdminSeeder(
                new AdminSeedProperties("", ""), users, passwordEncoder, passwordPolicy, transaction, audit);

        assertThat(unset.seedAdmin()).isFalse();
    }
}
