package io.github.surmani.ticketflow.auth.security;

import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Loads accounts for Spring Security, by e-mail. Used by the login (#14).
 *
 * <p>Only {@link UserStatus#ACTIVE} accounts are enabled; {@link UserStatus#LOCKED} accounts are reported as locked.
 * Defining this bean also stops Spring Boot from creating a default user with a generated password.
 */
@Service
public class AccountUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public AccountUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        User user;
        try {
            user = users.findByEmail(email).orElseThrow(AccountUserDetailsService::notFound);
        } catch (IllegalArgumentException | NullPointerException invalidEmail) {
            throw notFound();
        }
        return org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password(user.getPasswordHash())
                .roles(user.getRoles().stream().map(Enum::name).toArray(String[]::new))
                .disabled(user.getStatus() != UserStatus.ACTIVE && user.getStatus() != UserStatus.LOCKED)
                .accountLocked(user.getStatus() == UserStatus.LOCKED)
                .build();
    }

    // The message never includes the e-mail, so it cannot leak into logs.
    private static UsernameNotFoundException notFound() {
        return new UsernameNotFoundException("Account not found");
    }
}
