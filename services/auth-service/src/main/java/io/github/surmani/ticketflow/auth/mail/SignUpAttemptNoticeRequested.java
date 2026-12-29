package io.github.surmani.ticketflow.auth.mail;

/**
 * Someone tried to register with an e-mail that already has an account: its owner is told by e-mail, while the API
 * response stays the same as for a new registration.
 *
 * @param email the recipient, owner of the existing account
 */
public record SignUpAttemptNoticeRequested(String email) {

    /** Never prints the e-mail. */
    @Override
    public String toString() {
        return "SignUpAttemptNoticeRequested[email=<redacted>]";
    }
}
