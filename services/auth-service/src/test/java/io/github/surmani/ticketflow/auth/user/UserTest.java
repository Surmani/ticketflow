package io.github.surmani.ticketflow.auth.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class UserTest {

    private static final String HASH = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA";

    @Test
    void registerCreatesPendingCustomerWithNormalizedEmail() {
        User user = User.register("  Lucas@Example.COM ", HASH);

        assertThat(user.getEmail()).isEqualTo("lucas@example.com");
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
        assertThat(user.getRoles()).containsExactly(Role.CUSTOMER);
        assertThat(user.getPasswordHash()).isEqualTo(HASH);
    }

    @Test
    void toStringNeverExposesPasswordHashOrEmail() {
        User user = User.register("lucas@example.com", HASH);

        assertThat(user.toString())
                .doesNotContain(HASH)
                .doesNotContain("argon2")
                .doesNotContain("lucas@example.com");
    }

    @Test
    void rejectsBlankPasswordHash() {
        assertThatThrownBy(() -> User.register("lucas@example.com", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.register("lucas@example.com", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBlankOrTooLongEmail() {
        assertThatThrownBy(() -> User.register("   ", HASH)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.register("a".repeat(User.EMAIL_MAX_LENGTH + 1), HASH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.register(null, HASH)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void rolesAreReadOnlyOutsideTheEntity() {
        User user = User.register("lucas@example.com", HASH);

        assertThatThrownBy(() -> user.getRoles().add(Role.ADMIN)).isInstanceOf(UnsupportedOperationException.class);

        user.grantRole(Role.ORGANIZER);
        user.revokeRole(Role.CUSTOMER);
        assertThat(user.getRoles()).containsExactly(Role.ORGANIZER);
    }

    @Test
    void cannotRevokeTheLastRole() {
        User user = User.register("lucas@example.com", HASH);

        assertThatThrownBy(() -> user.revokeRole(Role.CUSTOMER)).isInstanceOf(IllegalStateException.class);
        assertThat(user.getRoles()).containsExactly(Role.CUSTOMER);
    }
}
