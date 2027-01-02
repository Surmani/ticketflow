package io.github.surmani.ticketflow.event.web;

import io.github.surmani.ticketflow.common.web.SafeProblemHandler;
import io.github.surmani.ticketflow.event.catalog.EventNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the event-service's errors into RFC 9457 problem responses. Malformed requests, validation errors and
 * unexpected errors are handled by {@link SafeProblemHandler}, shared with the other services.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends SafeProblemHandler {

    @ExceptionHandler(EventNotFoundException.class)
    ProblemDetail handleEventNotFound() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No event with this id.");
        problem.setTitle("Event not found");
        return problem;
    }
}
