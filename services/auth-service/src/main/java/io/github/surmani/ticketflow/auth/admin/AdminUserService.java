package io.github.surmani.ticketflow.auth.admin;

import io.github.surmani.ticketflow.auth.audit.AuditEventType;
import io.github.surmani.ticketflow.auth.audit.AuditLog;
import io.github.surmani.ticketflow.auth.session.RefreshTokenService;
import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserRepository;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User management for admins.
 *
 * <p>Access is checked here with {@code @PreAuthorize}, not only on the controller, so no other caller can reach these
 * operations without the role. Every change that takes rights away (lock, disable, role removal) also ends the user's
 * sessions: the new rights apply at the next login. Access tokens already issued stay valid until they expire (at most
 * 15 minutes).
 *
 * <p>There is always at least one active admin: changes that could remove one are serialized by a database lock and
 * refused if no other active admin would be left. The calling admin must still be an active admin in the database, not
 * only in their (up to 15-minute-old) token.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserService {

    private static final Logger LOG = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository users;
    private final RefreshTokenService refreshTokens;
    private final AuditLog audit;

    AdminUserService(UserRepository users, RefreshTokenService refreshTokens, AuditLog audit) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> list(UserStatus status, Pageable pageable) {
        Page<User> page = status == null ? users.findAll(pageable) : users.findByStatus(status, pageable);
        return page.map(AdminUserResponse::of);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse get(UUID userId) {
        return AdminUserResponse.of(users.findById(userId).orElseThrow(UserNotFoundException::new));
    }

    /**
     * Changes the status of an account. An admin cannot change their own status, so they cannot lock themselves out.
     * Setting a pending account to {@code ACTIVE} verifies it by hand (for example for a support case); it is logged
     * like every admin action.
     */
    @Transactional
    public AdminUserResponse changeStatus(UUID adminId, UUID userId, UserStatus status) {
        if (status == UserStatus.PENDING_VERIFICATION) {
            throw new AdminActionNotAllowedException("An account cannot be set back to pending verification.");
        }
        if (adminId.equals(userId)) {
            throw new AdminActionNotAllowedException("Admins cannot change the status of their own account.");
        }
        users.lockAdminMembership();
        requireActiveAdmin(adminId);
        User user = users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        if (status != UserStatus.ACTIVE && isActiveAdmin(user)) {
            requireAnotherActiveAdmin(userId);
        }
        UserStatus previous = user.getStatus();
        user.changeStatus(status);
        if (status != UserStatus.ACTIVE) {
            refreshTokens.endAllSessions(userId);
        }
        if (previous != status) {
            audit.record(AuditEventType.ACCOUNT_STATUS_CHANGED, userId, "from=" + previous + ", to=" + status);
        }
        LOG.info("Admin action: adminId={}, action=change-status, userId={}, status={}", adminId, userId, status);
        return AdminUserResponse.of(user);
    }

    @Transactional
    public AdminUserResponse grantRole(UUID adminId, UUID userId, Role role) {
        users.lockAdminMembership();
        requireActiveAdmin(adminId);
        User user = users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        if (!user.getRoles().contains(role)) {
            user.grantRole(role);
            audit.record(AuditEventType.ROLE_GRANTED, userId, "role=" + role);
        }
        LOG.info("Admin action: adminId={}, action=grant-role, userId={}, role={}", adminId, userId, role);
        return AdminUserResponse.of(user);
    }

    /** Removes a role. An admin cannot remove their own admin role, and the last active admin keeps it. */
    @Transactional
    public AdminUserResponse revokeRole(UUID adminId, UUID userId, Role role) {
        if (adminId.equals(userId) && role == Role.ADMIN) {
            throw new AdminActionNotAllowedException("Admins cannot remove their own admin role.");
        }
        users.lockAdminMembership();
        requireActiveAdmin(adminId);
        User user = users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        if (role == Role.ADMIN && isActiveAdmin(user)) {
            requireAnotherActiveAdmin(userId);
        }
        if (user.getRoles().contains(role) && user.getRoles().size() == 1) {
            throw new AdminActionNotAllowedException("A user must keep at least one role.");
        }
        if (user.getRoles().contains(role)) {
            user.revokeRole(role);
            refreshTokens.endAllSessions(userId);
            audit.record(AuditEventType.ROLE_REVOKED, userId, "role=" + role);
        }
        LOG.info("Admin action: adminId={}, action=revoke-role, userId={}, role={}", adminId, userId, role);
        return AdminUserResponse.of(user);
    }

    private void requireActiveAdmin(UUID adminId) {
        boolean active = users.findById(adminId).map(this::isActiveAdmin).orElse(false);
        if (!active) {
            // A token issued before the admin was locked or demoted is still valid for up to 15 minutes.
            throw new AccessDeniedException("The caller is no longer an active admin");
        }
    }

    private void requireAnotherActiveAdmin(UUID userId) {
        if (users.countByRoleAndStatusExcluding(Role.ADMIN, UserStatus.ACTIVE, userId) == 0) {
            throw new AdminActionNotAllowedException("At least one active admin must remain.");
        }
    }

    private boolean isActiveAdmin(User user) {
        return user.getStatus() == UserStatus.ACTIVE && user.getRoles().contains(Role.ADMIN);
    }
}
