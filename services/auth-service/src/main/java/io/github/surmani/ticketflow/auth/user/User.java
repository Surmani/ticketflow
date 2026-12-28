package io.github.surmani.ticketflow.auth.user;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

/**
 * A user account.
 *
 * <p>The password is only ever held as a one-way hash, produced by the password encoder (Argon2id, #12). The hash is
 * never exposed in {@link #toString()}, so it cannot end up in logs by accident.
 */
@Entity
@Table(name = "users")
public class User {

    /** Maximum e-mail length (RFC 5321 path limit). */
    public static final int EMAIL_MAX_LENGTH = 320;

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(nullable = false, length = EMAIL_MAX_LENGTH)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private Set<Role> roles = EnumSet.noneOf(Role.class);

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    /** Required by JPA. */
    protected User() {}

    private User(String email, String passwordHash) {
        this.email = normalizeEmail(email);
        this.passwordHash = requireHash(passwordHash);
        this.status = UserStatus.PENDING_VERIFICATION;
        this.roles.add(Role.CUSTOMER);
    }

    /**
     * Creates a new account, pending e-mail verification, with the {@link Role#CUSTOMER} role.
     *
     * @param email the e-mail; it is trimmed and stored in lower case
     * @param passwordHash the already hashed password, never the plain-text password
     */
    public static User register(String email, String passwordHash) {
        return new User(email, passwordHash);
    }

    /** Normalizes an e-mail for storage and lookup: trimmed and in lower case. */
    public static String normalizeEmail(String email) {
        Objects.requireNonNull(email, "email must not be null");
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > EMAIL_MAX_LENGTH) {
            throw new IllegalArgumentException("email must have between 1 and " + EMAIL_MAX_LENGTH + " characters");
        }
        return normalized;
    }

    private static String requireHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        return passwordHash;
    }

    /** Replaces the password hash, for example after a password reset. */
    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = requireHash(newPasswordHash);
    }

    /** Changes the account status. */
    public void changeStatus(UserStatus newStatus) {
        this.status = Objects.requireNonNull(newStatus, "status must not be null");
    }

    /** Grants a role to the user. */
    public void grantRole(Role role) {
        roles.add(Objects.requireNonNull(role, "role must not be null"));
    }

    /**
     * Revokes a role from the user.
     *
     * @throws IllegalStateException if it is the user's last role: every account must keep at least one role
     */
    public void revokeRole(Role role) {
        if (roles.contains(role) && roles.size() == 1) {
            throw new IllegalStateException("a user must keep at least one role");
        }
        roles.remove(role);
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserStatus getStatus() {
        return status;
    }

    /** Returns a read-only view of the user's roles. */
    public Set<Role> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof User user)) {
            return false;
        }
        // Uses the getter, so it also works when 'other' is a Hibernate lazy proxy.
        return id != null && id.equals(user.getId());
    }

    /** Constant, so the hash does not change when the id is assigned or when comparing with a Hibernate proxy. */
    @Override
    public int hashCode() {
        return User.class.hashCode();
    }

    /** Never includes the password hash or the e-mail, so a logged user does not leak personal data. */
    @Override
    public String toString() {
        return "User{id=" + id + ", status=" + status + ", roles=" + roles + '}';
    }
}
