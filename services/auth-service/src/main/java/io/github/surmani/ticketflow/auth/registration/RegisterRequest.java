package io.github.surmani.ticketflow.auth.registration;

import io.github.surmani.ticketflow.auth.security.AcceptablePassword;
import io.github.surmani.ticketflow.auth.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/register}. */
public record RegisterRequest(
        @NotBlank @Email @Size(max = User.EMAIL_MAX_LENGTH) String email,
        @AcceptablePassword String password) {

    /** Never prints the password or the e-mail, so the request cannot leak into logs. */
    @Override
    public String toString() {
        return "RegisterRequest[email=<redacted>, password=<redacted>]";
    }
}
