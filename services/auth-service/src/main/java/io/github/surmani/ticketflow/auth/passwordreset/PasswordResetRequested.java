package io.github.surmani.ticketflow.auth.passwordreset;

/**
 * Someone asked for a reset link for this (normalized) e-mail. Handled in the background, so the request takes the same
 * time whether or not the e-mail has an account.
 */
record PasswordResetRequested(String email) {

    @Override
    public String toString() {
        return "PasswordResetRequested[email=<redacted>]";
    }
}
