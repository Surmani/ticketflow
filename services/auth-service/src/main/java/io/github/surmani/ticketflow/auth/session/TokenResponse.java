package io.github.surmani.ticketflow.auth.session;

import io.github.surmani.ticketflow.auth.jwt.AccessToken;

/**
 * Tokens returned by login and refresh.
 *
 * @param accessToken the JWT, sent as {@code Authorization: Bearer <token>}
 * @param tokenType always {@code Bearer}
 * @param expiresIn seconds until the access token expires
 * @param refreshToken opaque token to get a new pair of tokens; it works only once
 * @param refreshExpiresIn seconds until the refresh token expires
 */
public record TokenResponse(
        String accessToken, String tokenType, long expiresIn, String refreshToken, long refreshExpiresIn) {

    /** Builds the response from a new access token and refresh token. */
    public static TokenResponse of(AccessToken accessToken, IssuedRefreshToken refreshToken) {
        return new TokenResponse(
                accessToken.value(),
                "Bearer",
                accessToken.expiresIn().toSeconds(),
                refreshToken.value(),
                refreshToken.expiresIn().toSeconds());
    }

    /** Never prints the tokens. */
    @Override
    public String toString() {
        return "TokenResponse[accessToken=<redacted>, refreshToken=<redacted>, expiresIn=" + expiresIn + "]";
    }
}
