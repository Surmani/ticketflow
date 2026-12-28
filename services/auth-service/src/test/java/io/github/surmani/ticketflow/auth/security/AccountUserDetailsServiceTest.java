package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class AccountUserDetailsServiceTest {

    private static final String HASH = "{argon2id}$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA";

    private final UserRepository users = mock(UserRepository.class);
    private final AccountUserDetailsService service = new AccountUserDetailsService(users);

    @Test
    void activeAccountIsEnabledWithItsRoles() {
        User user = User.register("lucas@example.com", HASH);
        user.changeStatus(UserStatus.ACTIVE);
        user.grantRole(Role.ORGANIZER);
        when(users.findByEmail("lucas@example.com")).thenReturn(Optional.of(user));

        UserDetails details = service.loadUserByUsername("lucas@example.com");

        assertThat(details.isEnabled()).isTrue();
        assertThat(details.isAccountNonLocked()).isTrue();
        assertThat(details.getPassword()).isEqualTo(HASH);
        assertThat(details.getAuthorities())
                .extracting(Object::toString)
                .containsExactlyInAnyOrder("ROLE_CUSTOMER", "ROLE_ORGANIZER");
    }

    @Test
    void pendingAccountIsDisabled() {
        when(users.findByEmail("lucas@example.com")).thenReturn(Optional.of(User.register("lucas@example.com", HASH)));

        assertThat(service.loadUserByUsername("lucas@example.com").isEnabled()).isFalse();
    }

    @Test
    void lockedAccountIsLocked() {
        User user = User.register("lucas@example.com", HASH);
        user.changeStatus(UserStatus.LOCKED);
        when(users.findByEmail("lucas@example.com")).thenReturn(Optional.of(user));

        assertThat(service.loadUserByUsername("lucas@example.com").isAccountNonLocked())
                .isFalse();
    }

    @Test
    void unknownOrInvalidEmailIsNotFoundWithoutEchoingIt() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        when(users.findByEmail(" ")).thenThrow(new IllegalArgumentException("invalid"));

        assertThatThrownBy(() -> service.loadUserByUsername("nobody@example.com"))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageNotContaining("nobody");
        assertThatThrownBy(() -> service.loadUserByUsername(" ")).isInstanceOf(UsernameNotFoundException.class);
    }
}
