package io.github.surmani.ticketflow.auth.admin;

/** No user with this id (HTTP 404). */
public class UserNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UserNotFoundException() {
        super("User not found");
    }
}
