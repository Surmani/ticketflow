package io.github.surmani.ticketflow.event.web;

import io.github.surmani.ticketflow.common.web.SafeProblemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the event-service's errors into RFC 9457 problem responses. Malformed requests, validation errors and
 * unexpected errors are handled by {@link SafeProblemHandler}, shared with the other services.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends SafeProblemHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException e) {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Nothing was found with this id.");
        problem.setTitle(e.title());
        return problem;
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setTitle(e.title());
        return problem;
    }

    /** Two requests changed the same row at the same moment: the second one loses, as with a stale version. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handleConcurrentChange() {
        return Versions.stale().getBody();
    }

    /**
     * A database constraint refused the change, for example two venues created with the same name at the same moment.
     * The database message names tables and values, so it is logged by type only and never returned.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleConstraintViolation(DataIntegrityViolationException e) {
        LOG.info("Change refused by a database constraint: {}", e.getClass().getSimpleName());
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "This change conflicts with existing data.");
        problem.setTitle("Conflicting data");
        return problem;
    }
}
