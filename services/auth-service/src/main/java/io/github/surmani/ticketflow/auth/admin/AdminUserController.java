package io.github.surmani.ticketflow.auth.admin;

import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** User management. Every endpoint requires the {@code ADMIN} role. */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
class AdminUserController {

    private final AdminUserService adminUsers;

    AdminUserController(AdminUserService adminUsers) {
        this.adminUsers = adminUsers;
    }

    /** Lists users, newest first, optionally filtered by status. */
    @GetMapping
    AdminPage<AdminUserResponse> list(
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return AdminPage.of(
                adminUsers.list(status, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))));
    }

    @GetMapping("/{userId}")
    AdminUserResponse get(@PathVariable UUID userId) {
        return adminUsers.get(userId);
    }

    @PutMapping("/{userId}/status")
    AdminUserResponse changeStatus(
            @AuthenticationPrincipal Jwt admin,
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeStatusRequest request) {
        return adminUsers.changeStatus(adminId(admin), userId, request.status());
    }

    @PutMapping("/{userId}/roles/{role}")
    AdminUserResponse grantRole(
            @AuthenticationPrincipal Jwt admin, @PathVariable UUID userId, @PathVariable Role role) {
        return adminUsers.grantRole(adminId(admin), userId, role);
    }

    @DeleteMapping("/{userId}/roles/{role}")
    AdminUserResponse revokeRole(
            @AuthenticationPrincipal Jwt admin, @PathVariable UUID userId, @PathVariable Role role) {
        return adminUsers.revokeRole(adminId(admin), userId, role);
    }

    private static UUID adminId(Jwt admin) {
        return UUID.fromString(admin.getSubject());
    }
}
