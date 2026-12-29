package io.github.surmani.ticketflow.auth.passwordreset;

/** Response of {@code POST /api/v1/auth/password/forgot}, identical whether or not the e-mail has an account. */
public record ForgotPasswordResponse(String message) {

    public static final ForgotPasswordResponse ACCEPTED = new ForgotPasswordResponse(
            "If an active account uses this e-mail, a link to reset the password will be sent to it.");
}
