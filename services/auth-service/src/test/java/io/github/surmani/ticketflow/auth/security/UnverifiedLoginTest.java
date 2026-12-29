package io.github.surmani.ticketflow.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/** An account that has not verified its e-mail cannot log in, even with the right password. */
class UnverifiedLoginTest {

    private static final String PASSWORD = "violet-tram-orbit-77";

    private final PasswordEncoder encoder = new PasswordHashingConfig().passwordEncoder();
    private final UserRepository users = mock(UserRepository.class);
    private final DaoAuthenticationProvider provider = provider();

    @Test
    void pendingAccountIsRejectedWithTheRightPassword() {
        when(users.findByEmail("lucas@example.com"))
                .thenReturn(Optional.of(User.register("lucas@example.com", encoder.encode(PASSWORD))));

        assertThatThrownBy(() -> provider.authenticate(
                        UsernamePasswordAuthenticationToken.unauthenticated("lucas@example.com", PASSWORD)))
                .isInstanceOf(DisabledException.class);
    }

    @Test
    void activeAccountIsAccepted() {
        User user = User.register("lucas@example.com", encoder.encode(PASSWORD));
        user.changeStatus(UserStatus.ACTIVE);
        when(users.findByEmail("lucas@example.com")).thenReturn(Optional.of(user));

        assertThat(provider.authenticate(
                                UsernamePasswordAuthenticationToken.unauthenticated("lucas@example.com", PASSWORD))
                        .isAuthenticated())
                .isTrue();
    }

    private DaoAuthenticationProvider provider() {
        DaoAuthenticationProvider dao = new DaoAuthenticationProvider(new AccountUserDetailsService(users));
        dao.setPasswordEncoder(encoder);
        return dao;
    }
}
