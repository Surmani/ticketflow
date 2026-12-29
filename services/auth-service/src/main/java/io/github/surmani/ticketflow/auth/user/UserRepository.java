package io.github.surmani.ticketflow.auth.user;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence of {@link User} accounts. */
public interface UserRepository extends JpaRepository<User, UUID> {

    /** Finds a user by e-mail, ignoring case and surrounding spaces. */
    default Optional<User> findByEmail(String email) {
        return findByEmailNormalized(User.normalizeEmail(email));
    }

    /** Checks whether an e-mail is already registered, ignoring case and surrounding spaces. */
    default boolean existsByEmail(String email) {
        return existsByEmailNormalized(User.normalizeEmail(email));
    }

    /** Use {@link #findByEmail(String)}: this method expects an already normalized e-mail. */
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailNormalized(@Param("email") String email);

    /** Use {@link #existsByEmail(String)}: this method expects an already normalized e-mail. */
    @Query("select count(u) > 0 from User u where u.email = :email")
    boolean existsByEmailNormalized(@Param("email") String email);

    /** Active users that hold a role, other than the given one. */
    @Query("select count(u) from User u where :role member of u.roles and u.status = :status and u.id <> :excludedId")
    long countByRoleAndStatusExcluding(
            @Param("role") Role role, @Param("status") UserStatus status, @Param("excludedId") UUID excludedId);

    /**
     * Takes a transaction-scoped PostgreSQL advisory lock that serializes every change to who is an active admin, so
     * two concurrent changes cannot both see "another admin is left" and remove the last two.
     */
    @Query(
            value = "select 1 from (select pg_advisory_xact_lock(hashtext('auth:admin-membership'))) as locked",
            nativeQuery = true)
    int lockAdminMembership();

    /** Users with the given status, one page at a time. */
    Page<User> findByStatus(UserStatus status, Pageable pageable);

    /** Finds a user and locks its row until the transaction ends, to serialize changes to the same account. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);
}
