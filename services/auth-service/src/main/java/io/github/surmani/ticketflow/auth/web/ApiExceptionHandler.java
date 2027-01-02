package io.github.surmani.ticketflow.auth.web;

import io.github.surmani.ticketflow.auth.admin.AdminActionNotAllowedException;
import io.github.surmani.ticketflow.auth.admin.UserNotFoundException;
import io.github.surmani.ticketflow.auth.login.LoginFailedException;
import io.github.surmani.ticketflow.auth.passwordreset.InvalidPasswordResetTokenException;
import io.github.surmani.ticketflow.auth.ratelimit.RateLimitExceededException;
import io.github.surmani.ticketflow.auth.security.PasswordHashingLimiter.HashingCapacityExceededException;
import io.github.surmani.ticketflow.auth.session.InvalidRefreshTokenException;
import io.github.surmani.ticketflow.auth.verification.InvalidVerificationTokenException;
import io.github.surmani.ticketflow.common.web.SafeProblemHandler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the auth-service's errors into RFC 9457 {@link ProblemDetail} responses. Malformed requests, validation errors
 * and unexpected errors are handled by {@link SafeProblemHandler}, shared with the other services.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends SafeProblemHandler {

    /**
     * Failed login. Unknown e-mail and wrong password get the same 401. The account status (not active, locked) is only
     * told after the password was proven correct, so it reveals nothing to someone who does not know the password.
     */
    @ExceptionHandler(LoginFailedException.class)
    ProblemDetail handleLoginFailed(LoginFailedException ex) {
        ProblemDetail problem = switch (ex.reason()) {
            case BAD_CREDENTIALS -> {
                ProblemDetail p =
                        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Invalid e-mail or password.");
                p.setTitle("Invalid credentials");
                yield p;
            }
            case NOT_ACTIVE -> {
                ProblemDetail p = ProblemDetail.forStatusAndDetail(
                        HttpStatus.FORBIDDEN,
                        "This account is not active. If you have not verified your e-mail yet, use the link we sent"
                                + " you or request a new one.");
                p.setTitle("Account not active");
                yield p;
            }
            case LOCKED -> {
                ProblemDetail p = ProblemDetail.forStatusAndDetail(
                        HttpStatus.FORBIDDEN, "This account is temporarily locked. Please try again later.");
                p.setTitle("Account locked");
                yield p;
            }
        };
        return problem;
    }

    /** Same answer for every unusable refresh token: the client must log in again. */
    @ExceptionHandler(InvalidRefreshTokenException.class)
    ProblemDetail handleInvalidRefreshToken() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, "The session has expired or was ended. Please log in again.");
        problem.setTitle("Invalid refresh token");
        return problem;
    }

    /** Same answer for unknown, malformed, expired or used tokens, so tokens cannot be probed. */
    @ExceptionHandler(InvalidVerificationTokenException.class)
    ProblemDetail handleInvalidVerificationToken() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "The verification link is invalid or has expired. Request a new one.");
        problem.setTitle("Invalid verification link");
        return problem;
    }

    @ExceptionHandler(UserNotFoundException.class)
    ProblemDetail handleUserNotFound() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No user with this id.");
        problem.setTitle("User not found");
        return problem;
    }

    /** The messages are fixed texts written in the code, never user input. */
    @ExceptionHandler(AdminActionNotAllowedException.class)
    ProblemDetail handleAdminActionNotAllowed(AdminActionNotAllowedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setTitle("Action not allowed");
        return problem;
    }

    /** Same answer for every unusable reset link: the user asks for a new one. */
    @ExceptionHandler(InvalidPasswordResetTokenException.class)
    ProblemDetail handleInvalidPasswordResetToken() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "This reset link is invalid, expired or was already used. Please ask for a new one.");
        problem.setTitle("Invalid reset link");
        return problem;
    }

    /** Rate limit or login lockout: the same answer for both, so a lockout reveals nothing about the account. */
    @ExceptionHandler(RateLimitExceededException.class)
    ResponseEntity<ProblemDetail> handleRateLimitExceeded(RateLimitExceededException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please try again later.");
        problem.setTitle("Too many requests");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfterSeconds()))
                .body(problem);
    }

    /** The service is busy hashing passwords: the client should retry a bit later. */
    @ExceptionHandler(HashingCapacityExceededException.class)
    ResponseEntity<ProblemDetail> handleHashingCapacityExceeded() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS, "The service is busy. Please try again in a few seconds.");
        problem.setTitle("Too many requests");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, "5")
                .body(problem);
    }
}
