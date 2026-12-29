package io.github.surmani.ticketflow.auth.session;

/**
 * The refresh token is unknown, malformed, expired, revoked or reused, or its account cannot log in. The reason is not
 * told apart in the response.
 */
public class InvalidRefreshTokenException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidRefreshTokenException() {
        super("Invalid refresh token");
    }
}
