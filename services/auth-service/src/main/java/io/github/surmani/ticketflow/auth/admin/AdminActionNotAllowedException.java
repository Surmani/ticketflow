package io.github.surmani.ticketflow.auth.admin;

/** The admin action conflicts with a rule (HTTP 409), for example an admin removing their own admin role. */
public class AdminActionNotAllowedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AdminActionNotAllowedException(String message) {
        super(message);
    }
}
