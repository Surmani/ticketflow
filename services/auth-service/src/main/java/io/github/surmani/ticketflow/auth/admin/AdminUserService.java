package io.github.surmani.ticketflow.auth.admin;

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
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserService {

    private static final Logger LOG = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository users;
    private final RefreshTokenService refreshTokens;

    AdminUserService(UserRepository users, RefreshTokenService refreshTokens) {
        this.users = users;
        this.refreshTokens = refreshTokens;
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
     */
    @Transactional
    public AdminUserResponse changeStatus(UUID adminId, UUID userId, UserStatus status) {
        if (status == UserStatus.PENDING_VERIFICATION) {
            throw new AdminActionNotAllowedException("An account cannot be set back to pending verification.");
        }
        if (adminId.equals(userId)) {
            throw new AdminActionNotAllowedException("Admins cannot change the status of their own account.");
        }
        User user = users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        user.changeStatus(status);
        if (status != UserStatus.ACTIVE) {
            refreshTokens.endAllSessions(userId);
        }
        LOG.info("Admin action: adminId={}, action=change-status, userId={}, status={}", adminId, userId, status);
        return AdminUserResponse.of(user);
    }

    @Transactional
    public AdminUserResponse grantRole(UUID adminId, UUID userId, Role role) {
        User user = users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        user.grantRole(role);
        LOG.info("Admin action: adminId={}, action=grant-role, userId={}, role={}", adminId, userId, role);
        return AdminUserResponse.of(user);
    }

    /** Removes a role. An admin cannot remove their own admin role, so there is always at least one admin left. */
    @Transactional
    public AdminUserResponse revokeRole(UUID adminId, UUID userId, Role role) {
        if (adminId.equals(userId) && role == Role.ADMIN) {
            throw new AdminActionNotAllowedException("Admins cannot remove their own admin role.");
        }
        User user = users.findByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        if (user.getRoles().contains(role) && user.getRoles().size() == 1) {
            throw new AdminActionNotAllowedException("A user must keep at least one role.");
        }
        if (user.getRoles().contains(role)) {
            user.revokeRole(role);
            refreshTokens.endAllSessions(userId);
        }
        LOG.info("Admin action: adminId={}, action=revoke-role, userId={}, role={}", adminId, userId, role);
        return AdminUserResponse.of(user);
    }
}
