package io.github.surmani.ticketflow.auth.passwordreset;

/** The reset token is malformed, unknown, expired or used, or the account cannot reset its password. */
public class InvalidPasswordResetTokenException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidPasswordResetTokenException() {
        super("Invalid password reset token");
    }
}
