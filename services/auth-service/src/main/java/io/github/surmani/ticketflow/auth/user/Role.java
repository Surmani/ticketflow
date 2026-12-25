package io.github.surmani.ticketflow.auth.user;

/** Roles a user can have. Permissions per role are defined in the RBAC issue (#18). */
public enum Role {
    /** Buys tickets. Default role of a new account. */
    CUSTOMER,
    /** Creates and manages events. */
    ORGANIZER,
    /** Manages the platform. */
    ADMIN
}
