package io.github.surmani.ticketflow.auth.audit;

/** The security events that are recorded. */
public enum AuditEventType {
    USER_REGISTERED,
    EMAIL_VERIFIED,
    LOGIN_SUCCEEDED,
    /**
     * Wrong password or unknown e-mail ({@code reason=BAD_CREDENTIALS}), or correct password on an inactive account.
     */
    LOGIN_FAILED,
    /** Too many failed logins: the e-mail is temporarily locked. */
    LOGIN_LOCKOUT_STARTED,
    SESSION_ENDED,
    ALL_SESSIONS_ENDED,
    /** A replaced refresh token was presented again: possible token theft, the session was revoked. */
    REFRESH_TOKEN_REUSE_DETECTED,
    PASSWORD_RESET_REQUESTED,
    PASSWORD_CHANGED,
    ACCOUNT_STATUS_CHANGED,
    ROLE_GRANTED,
    ROLE_REVOKED,
    ADMIN_SEEDED
}
