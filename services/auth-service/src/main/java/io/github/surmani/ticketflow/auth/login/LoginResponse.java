package io.github.surmani.ticketflow.auth.login;

import io.github.surmani.ticketflow.auth.jwt.AccessToken;

/**
 * Successful login.
 *
 * @param accessToken the JWT, sent as {@code Authorization: Bearer <token>}
 * @param tokenType always {@code Bearer}
 * @param expiresIn seconds until the access token expires
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {

    static LoginResponse of(AccessToken token) {
        return new LoginResponse(token.value(), "Bearer", token.expiresIn().toSeconds());
    }

    /** Never prints the token. */
    @Override
    public String toString() {
        return "LoginResponse[accessToken=<redacted>, tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
