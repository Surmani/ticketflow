package io.github.surmani.ticketflow.auth.jwt;

import java.time.Duration;

/**
 * A signed access token.
 *
 * @param value the compact JWT
 * @param expiresIn how long it is valid
 */
public record AccessToken(String value, Duration expiresIn) {

    /** Never prints the token. */
    @Override
    public String toString() {
        return "AccessToken[value=<redacted>, expiresIn=" + expiresIn + "]";
    }
}
