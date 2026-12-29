package io.github.surmani.ticketflow.auth.verification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Handles resend requests in the background, off the request thread. */
@Component
class VerificationResendListener {

    private static final Logger LOG = LoggerFactory.getLogger(VerificationResendListener.class);

    private final EmailVerificationService verificationService;

    VerificationResendListener(EmailVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @Async
    @EventListener
    void onResendRequested(VerificationResendRequested event) {
        try {
            verificationService.resendNow(event.email());
        } catch (RuntimeException e) {
            // The exception message could contain the e-mail: log only its type.
            LOG.warn("Verification resend failed: {}", e.getClass().getSimpleName());
        }
    }
}
