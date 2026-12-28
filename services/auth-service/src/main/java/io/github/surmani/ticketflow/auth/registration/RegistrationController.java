package io.github.surmani.ticketflow.auth.registration;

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

    RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    /**
     * Registers an account. Always answers {@code 202 Accepted} with the same body for a valid request, so the response
     * does not reveal whether the e-mail was already registered.
     */
    @PostMapping("/register")
    ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        registrationService.register(request.email(), request.password());
        return ResponseEntity.accepted().body(RegistrationResponse.ACCEPTED);
    }
}
