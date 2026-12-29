package io.github.surmani.ticketflow.auth.registration;

/** Response of {@code POST /api/v1/auth/register}, identical whether or not the e-mail was already registered. */
public record RegistrationResponse(String message) {

    /** The single response for registration and resend requests. */
    public static final RegistrationResponse ACCEPTED =
            new RegistrationResponse("If this e-mail can be used, a verification link will be sent to it.");
}
