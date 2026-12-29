package io.github.surmani.ticketflow.auth.passwordreset;

import io.github.surmani.ticketflow.auth.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** "Forgot password" and password reset. */
@RestController
@RequestMapping("/api/v1/auth/password")
class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final RateLimiter rateLimiter;

    PasswordResetController(PasswordResetService passwordResetService, RateLimiter rateLimiter) {
        this.passwordResetService = passwordResetService;
        this.rateLimiter = rateLimiter;
    }

    /** Sends a reset link if the account exists. Always {@code 202} with the same body, whether or not it exists. */
    @PostMapping("/forgot")
    ResponseEntity<ForgotPasswordResponse> forgot(
            @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
        rateLimiter.checkPasswordResetRequest(http.getRemoteAddr(), request.email());
        passwordResetService.requestReset(request.email());
        return ResponseEntity.accepted().body(ForgotPasswordResponse.ACCEPTED);
    }

    /** Sets a new password: {@code 204} on success, {@code 400} for any invalid, expired or used token. */
    @PostMapping("/reset")
    ResponseEntity<Void> reset(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        rateLimiter.checkTokenUse(http.getRemoteAddr());
        passwordResetService.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }
}
