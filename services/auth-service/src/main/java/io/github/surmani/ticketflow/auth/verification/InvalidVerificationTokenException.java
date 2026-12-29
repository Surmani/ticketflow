package io.github.surmani.ticketflow.auth.verification;

/**
 * The verification token is unknown, malformed, expired or already used. The reason is not told apart in the response,
 * so it cannot be used to probe tokens.
 */
public class InvalidVerificationTokenException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidVerificationTokenException() {
        super("Invalid or expired verification token");
    }
}
