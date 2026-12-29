package io.github.surmani.ticketflow.auth.passwordreset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Looks up the account and sends the reset link in the background. */
@Component
class PasswordResetListener {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetListener.class);

    private final PasswordResetService passwordResetService;

    PasswordResetListener(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @Async
    @EventListener
    void onPasswordResetRequested(PasswordResetRequested event) {
        try {
            passwordResetService.sendLinkNow(event.email());
        } catch (RuntimeException e) {
            // The exception message could contain the e-mail: log only its type.
            LOG.warn("Password reset link failed: {}", e.getClass().getSimpleName());
        }
    }
}
