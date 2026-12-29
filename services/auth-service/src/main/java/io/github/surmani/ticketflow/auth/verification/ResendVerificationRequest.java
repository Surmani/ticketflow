package io.github.surmani.ticketflow.auth.verification;

import io.github.surmani.ticketflow.auth.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/verify-email/resend}. */
public record ResendVerificationRequest(
        @NotBlank @Email @Size(max = User.EMAIL_MAX_LENGTH) String email) {

    /** Never prints the e-mail. */
    @Override
    public String toString() {
        return "ResendVerificationRequest[email=<redacted>]";
    }
}
