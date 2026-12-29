package io.github.surmani.ticketflow.auth.user;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The authenticated user's own account. Requires a valid access token. */
@RestController
@RequestMapping("/api/v1/users")
class CurrentUserController {

    private final UserRepository users;

    CurrentUserController(UserRepository users) {
        this.users = users;
    }

    /**
     * Account of the user identified by the access token ({@code sub} claim).
     *
     * <p>The account must still be active: a token issued before the account was locked or disabled is refused here,
     * even though it has not expired yet.
     */
    @GetMapping("/me")
    CurrentUserResponse me(@AuthenticationPrincipal Jwt token) {
        UUID userId;
        try {
            userId = UUID.fromString(token.getSubject());
        } catch (IllegalArgumentException | NullPointerException invalidSubject) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        User user = users.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not active.");
        }
        return new CurrentUserResponse(
                user.getId(),
                user.getEmail(),
                user.getStatus(),
                user.getRoles().stream().map(Role::name).sorted().toList());
    }

    /** Response of {@code GET /api/v1/users/me}. */
    record CurrentUserResponse(UUID id, String email, UserStatus status, List<String> roles) {}
}
