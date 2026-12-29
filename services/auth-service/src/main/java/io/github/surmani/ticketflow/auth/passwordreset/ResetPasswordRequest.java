package io.github.surmani.ticketflow.auth.passwordreset;

import io.github.surmani.ticketflow.auth.security.AcceptablePassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/password/reset}. The new password follows the same policy as registration. */
public record ResetPasswordRequest(
        @NotBlank @Size(max = 128) String token,
        @AcceptablePassword String newPassword) {

    /** Never prints the token or the password. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[token=<redacted>, newPassword=<redacted>]";
    }
}
