package io.github.surmani.ticketflow.auth.login;

/** A login attempt failed. The reason decides the HTTP answer, never the e-mail or the password. */
public class LoginFailedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Why the login failed. */
    public enum Reason {
        /** Unknown e-mail or wrong password: never told apart. */
        BAD_CREDENTIALS,
        /** Right password, but the account is not active (e-mail not verified, or disabled). */
        NOT_ACTIVE,
        /** Right password, but the account is locked. */
        LOCKED
    }

    private final Reason reason;

    public LoginFailedException(Reason reason) {
        super("Login failed: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
