package io.github.surmani.ticketflow.auth.passwordreset;

import io.github.surmani.ticketflow.auth.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/password/forgot}. */
public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = User.EMAIL_MAX_LENGTH) String email) {

    /** Never prints the e-mail. */
    @Override
    public String toString() {
        return "ForgotPasswordRequest[email=<redacted>]";
    }
}
