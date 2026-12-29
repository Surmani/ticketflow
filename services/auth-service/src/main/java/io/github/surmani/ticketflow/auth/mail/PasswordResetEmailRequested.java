package io.github.surmani.ticketflow.auth.mail;

import java.time.Duration;

/** Send a password reset link. Published inside the transaction that stores the token. */
public record PasswordResetEmailRequested(String email, String token, Duration validity) {

    /** Never prints the e-mail or the token. */
    @Override
    public String toString() {
        return "PasswordResetEmailRequested[email=<redacted>, token=<redacted>]";
    }
}
