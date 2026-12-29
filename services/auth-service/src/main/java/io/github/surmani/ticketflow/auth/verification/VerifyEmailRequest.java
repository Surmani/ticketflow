package io.github.surmani.ticketflow.auth.verification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/auth/verify-email}. */
public record VerifyEmailRequest(@NotBlank @Size(max = 128) String token) {

    /** Never prints the token. */
    @Override
    public String toString() {
        return "VerifyEmailRequest[token=<redacted>]";
    }
}
