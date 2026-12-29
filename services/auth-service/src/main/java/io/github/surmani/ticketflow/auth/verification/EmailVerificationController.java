package io.github.surmani.ticketflow.auth.verification;

import io.github.surmani.ticketflow.auth.registration.RegistrationResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * E-mail verification endpoints.
 *
 * <p>The token is sent in a POST body, not in a GET URL, so it never appears in server access logs and is not used up
 * by e-mail link scanners or browser prefetching.
 */
@RestController
@RequestMapping("/api/v1/auth/verify-email")
class EmailVerificationController {

    private final EmailVerificationService verificationService;

    EmailVerificationController(EmailVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    /** Activates the account: {@code 204} on success, {@code 400} for any invalid, expired or used token. */
    @PostMapping
    ResponseEntity<Void> verify(@Valid @RequestBody VerifyEmailRequest request) {
        verificationService.verify(request.token());
        return ResponseEntity.noContent().build();
    }

    /** Sends a new link to a pending account. Always {@code 202} with the same body, whether or not it exists. */
    @PostMapping("/resend")
    ResponseEntity<RegistrationResponse> resend(@Valid @RequestBody ResendVerificationRequest request) {
        verificationService.resend(request.email());
        return ResponseEntity.accepted().body(RegistrationResponse.ACCEPTED);
    }
}
