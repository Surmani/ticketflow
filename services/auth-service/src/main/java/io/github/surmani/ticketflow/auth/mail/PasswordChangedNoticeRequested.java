package io.github.surmani.ticketflow.auth.mail;

/** Tell the owner that the password was changed, so an unexpected change does not go unnoticed. */
public record PasswordChangedNoticeRequested(String email) {

    /** Never prints the e-mail. */
    @Override
    public String toString() {
        return "PasswordChangedNoticeRequested[email=<redacted>]";
    }
}
