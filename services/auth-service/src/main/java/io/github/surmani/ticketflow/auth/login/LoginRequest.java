package io.github.surmani.ticketflow.auth.login;

import io.github.surmani.ticketflow.auth.security.PasswordPolicy;
import io.github.surmani.ticketflow.auth.user.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/login}. Only size limits are checked here: the password policy applies to new
 * passwords, not to logins.
 */
public record LoginRequest(
        @NotBlank @Size(max = User.EMAIL_MAX_LENGTH) String email,
        @NotBlank @Size(max = PasswordPolicy.MAX_LENGTH * 4) String password) {

    /** Never prints the password or the e-mail. */
    @Override
    public String toString() {
        return "LoginRequest[email=<redacted>, password=<redacted>]";
    }
}
