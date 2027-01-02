package io.github.surmani.ticketflow.event.catalog;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Persistence of {@link Event}s. The venue is always loaded in the same query (no N+1 when listing). */
public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    @Override
    @EntityGraph(attributePaths = "venue")
    Page<Event> findAll(Specification<Event> spec, Pageable pageable);

    @EntityGraph(attributePaths = "venue")
    Optional<Event> findByIdAndStatus(UUID id, EventStatus status);

    @EntityGraph(attributePaths = "venue")
    Optional<Event> findWithVenueById(UUID id);

    boolean existsByVenueId(UUID venueId);
}
