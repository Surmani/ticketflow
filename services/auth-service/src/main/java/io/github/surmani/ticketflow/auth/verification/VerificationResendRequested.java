package io.github.surmani.ticketflow.auth.verification;

/**
 * A new verification link was requested for an e-mail, which may or may not have a pending account.
 *
 * @param email the normalized e-mail
 */
record VerificationResendRequested(String email) {

    /** Never prints the e-mail. */
    @Override
    public String toString() {
        return "VerificationResendRequested[email=<redacted>]";
    }
}
