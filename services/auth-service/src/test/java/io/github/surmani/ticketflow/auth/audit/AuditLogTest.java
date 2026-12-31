package io.github.surmani.ticketflow.auth.audit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** An audit outage never fails a login attempt or a reset request. */
class AuditLogTest {

    private final AuditEventRepository events = mock(AuditEventRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final AuditLog audit = new AuditLog(
            events, EmailHasher.withKey("test key for the audit email hmac one"), Clock.systemUTC(), transactions);

    @Test
    void failedInsertDoesNotReachTheCaller() {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(events.saveAndFlush(any())).thenThrow(new DataAccessResourceFailureException("database down"));

        assertThatCode(() -> audit.recordForEmail(AuditEventType.LOGIN_FAILED, "ana@example.com", null))
                .doesNotThrowAnyException();
    }

    @Test
    void failedCommitDoesNotReachTheCaller() {
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        doThrow(new TransactionSystemException("commit failed"))
                .when(transactions)
                .commit(any());

        assertThatCode(() -> audit.recordForEmail(AuditEventType.PASSWORD_RESET_REQUESTED, "ana@example.com", null))
                .doesNotThrowAnyException();
    }

    @Test
    void noTransactionAvailableDoesNotReachTheCaller() {
        when(transactions.getTransaction(any())).thenThrow(new DataAccessResourceFailureException("no connection"));

        assertThatCode(() -> audit.recordForEmail(AuditEventType.LOGIN_LOCKOUT_STARTED, "ana@example.com", null))
                .doesNotThrowAnyException();
    }
}
