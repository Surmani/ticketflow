package io.github.surmani.ticketflow.auth.audit;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence of {@link AuditEvent}s. Events are only inserted, read and deleted after the retention period. */
interface AuditEventRepository extends JpaRepository<AuditEvent, UUID>, JpaSpecificationExecutor<AuditEvent> {

    /** Deletes up to {@code limit} events older than the cutoff; returns how many were deleted. */
    @Modifying
    @Query(
            value = "DELETE FROM audit_events WHERE id IN "
                    + "(SELECT id FROM audit_events WHERE occurred_at < :cutoff LIMIT :limit)",
            nativeQuery = true)
    int deleteBatchOlderThan(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
