package io.github.surmani.ticketflow.event.venue;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Persistence of {@link Venue}s. */
public interface VenueRepository extends JpaRepository<Venue, UUID> {

    /** Case-insensitive city match, served by the {@code lower(city)} index. */
    @Query("select v from Venue v where lower(v.city) = lower(:city)")
    Page<Venue> findByCity(String city, Pageable pageable);

    @Query("select count(v) > 0 from Venue v where lower(v.name) = lower(:name) and lower(v.city) = lower(:city)"
            + " and (:exceptId is null or v.id <> :exceptId)")
    boolean existsByNameAndCity(String name, String city, UUID exceptId);
}
