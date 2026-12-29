package io.github.surmani.ticketflow.auth.mail;

/**
 * A verification e-mail must be sent. Holds the plain token only in memory, for the e-mail body.
 *
 * @param email the recipient
 * @param token the plain verification token
 */
public record VerificationEmailRequested(String email, String token) {

    /** Never prints the e-mail or the token. */
    @Override
    public String toString() {
        return "VerificationEmailRequested[email=<redacted>, token=<redacted>]";
    }
}
