package io.github.surmani.ticketflow.auth.registration;

import io.github.surmani.ticketflow.auth.ratelimit.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Account registration endpoint. */
@RestController
@RequestMapping("/api/v1/auth")
class RegistrationController {

    private final RegistrationService registrationService;
    private final RateLimiter rateLimiter;

    RegistrationController(RegistrationService registrationService, RateLimiter rateLimiter) {
        this.registrationService = registrationService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Registers an account. Always answers {@code 202 Accepted} with the same body for a valid request, so the response
     * does not reveal whether the e-mail was already registered.
     */
    @PostMapping("/register")
    ResponseEntity<RegistrationResponse> register(
            @Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        rateLimiter.checkRegister(http.getRemoteAddr());
        registrationService.register(request.email(), request.password());
        return ResponseEntity.accepted().body(RegistrationResponse.ACCEPTED);
    }
}
