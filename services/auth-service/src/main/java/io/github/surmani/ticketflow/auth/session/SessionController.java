package io.github.surmani.ticketflow.auth.session;

import io.github.surmani.ticketflow.auth.jwt.AccessTokenService;
import io.github.surmani.ticketflow.auth.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Refresh, logout and logout from all devices. */
@RestController
@RequestMapping("/api/v1/auth")
class SessionController {

    private final RefreshTokenService refreshTokens;
    private final AccessTokenService accessTokens;
    private final RateLimiter rateLimiter;

    SessionController(RefreshTokenService refreshTokens, AccessTokenService accessTokens, RateLimiter rateLimiter) {
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.rateLimiter = rateLimiter;
    }

    /** Exchanges a refresh token for a new access token and a new refresh token. */
    @PostMapping("/refresh")
    ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request, HttpServletRequest http) {
        rateLimiter.checkTokenUse(http.getRemoteAddr());
        RefreshTokenService.Rotation rotation = refreshTokens.rotate(request.refreshToken());
        TokenResponse response = TokenResponse.of(accessTokens.issue(rotation.user()), rotation.refreshToken());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    /** Ends the session of the given refresh token. Always {@code 204}, also for an unknown token. */
    @PostMapping("/logout")
    ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request, HttpServletRequest http) {
        rateLimiter.checkTokenUse(http.getRemoteAddr());
        refreshTokens.endSession(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    /** Ends every session of the authenticated user. Requires a valid access token. */
    @PostMapping("/logout-all")
    ResponseEntity<Void> logoutAll(@AuthenticationPrincipal Jwt token) {
        refreshTokens.endAllSessions(UUID.fromString(token.getSubject()));
        return ResponseEntity.noContent().build();
    }
}
