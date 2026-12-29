package io.github.surmani.ticketflow.auth.session;

import java.time.Duration;

/**
 * A new refresh token, returned to the client once and never stored in plain text.
 *
 * @param value the opaque token
 * @param expiresIn how long it is valid
 */
public record IssuedRefreshToken(String value, Duration expiresIn) {

    /** Never prints the token. */
    @Override
    public String toString() {
        return "IssuedRefreshToken[value=<redacted>, expiresIn=" + expiresIn + "]";
    }
}
