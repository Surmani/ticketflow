package io.github.surmani.ticketflow.event.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void concurrentChangesAreReportedLikeAStaleVersion() {
        ObjectOptimisticLockingFailureException race = new ObjectOptimisticLockingFailureException("Event", "id");
        assertThat(race).isNotNull();

        ProblemDetail problem = handler.handleConcurrentChange();

        assertThat(problem.getStatus()).isEqualTo(412);
        assertThat(problem.getTitle()).isEqualTo("Changed by someone else");
    }

    @Test
    void constraintViolationsNeverShowTheDatabaseMessage() {
        ProblemDetail problem = handler.handleConstraintViolation(new DataIntegrityViolationException(
                "duplicate key value violates unique constraint \"ux_venues_name_city\" Key (name)=(Arena)"));

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getDetail()).doesNotContain("ux_venues", "Arena", "duplicate");
    }
}
