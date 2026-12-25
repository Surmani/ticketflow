package io.github.surmani.ticketflow.auth.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.surmani.ticketflow.auth.support.PostgresTestcontainer;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Runs the Flyway migrations on a real PostgreSQL and checks the user mapping and constraints. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainer.class)
class UserRepositoryIT {

    private static final String HASH = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA";

    @Autowired
    private UserRepository users;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void savesUserWithGeneratedIdRolesAndTimestamps() {
        User saved = users.saveAndFlush(User.register("Lucas@Example.com", HASH));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();

        User found = users.findById(saved.getId()).orElseThrow();
        assertThat(found.getEmail()).isEqualTo("lucas@example.com");
        assertThat(found.getRoles()).containsExactly(Role.CUSTOMER);
        assertThat(found.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
    }

    @Test
    void equalsWorksWithHibernateProxies() {
        User saved = users.saveAndFlush(User.register("lucas@example.com", HASH));
        entityManager.clear();

        User proxy = users.getReferenceById(saved.getId());

        assertThat(saved).isEqualTo(proxy).hasSameHashCodeAs(proxy);
        assertThat(Set.of(saved)).contains(proxy);
    }

    @Test
    void findsByEmailIgnoringCaseAndSpaces() {
        users.saveAndFlush(User.register("lucas@example.com", HASH));

        assertThat(users.findByEmail("  LUCAS@example.COM ")).isPresent();
        assertThat(users.existsByEmail("Lucas@Example.com")).isTrue();
        assertThat(users.existsByEmail("other@example.com")).isFalse();
    }

    @Test
    void rejectsDuplicateEmailRegardlessOfCase() {
        users.saveAndFlush(User.register("lucas@example.com", HASH));

        assertThatThrownBy(() -> users.saveAndFlush(User.register("LUCAS@EXAMPLE.COM", HASH)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsMixedCaseEmailWrittenOutsideTheApplication() {
        assertThatThrownBy(
                        () -> jdbc.update("insert into users (id, email, password_hash, status, created_at, updated_at)"
                                + " values (gen_random_uuid(), 'Mixed@Example.com', 'x', 'ACTIVE', now(), now())"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void storesOnlyTheHashNeverAPlainPassword() {
        User saved = users.saveAndFlush(User.register("lucas@example.com", HASH));

        String stored =
                jdbc.queryForObject("select password_hash from users where id = ?", String.class, saved.getId());
        assertThat(stored).isEqualTo(HASH).startsWith("$argon2id$");
    }
}
