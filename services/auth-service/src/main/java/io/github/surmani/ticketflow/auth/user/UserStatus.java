package io.github.surmani.ticketflow.auth.user;

/** Lifecycle of a user account. Only {@link #ACTIVE} accounts can log in. */
public enum UserStatus {
    /** Registered, waiting for e-mail verification. */
    PENDING_VERIFICATION,
    /** Verified and allowed to log in. */
    ACTIVE,
    /** Temporarily locked, for example after too many failed logins. */
    LOCKED,
    /** Disabled by an administrator or by the user. */
    DISABLED
}
