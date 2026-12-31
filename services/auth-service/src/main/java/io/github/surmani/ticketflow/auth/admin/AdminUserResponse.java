package io.github.surmani.ticketflow.auth.admin;

import io.github.surmani.ticketflow.auth.user.Role;
import io.github.surmani.ticketflow.auth.user.User;
import io.github.surmani.ticketflow.auth.user.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A user as admins see it. Never includes the password hash. */
public record AdminUserResponse(
        UUID id, String email, UserStatus status, List<Role> roles, Instant createdAt, Instant updatedAt) {

    static AdminUserResponse of(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getEmail(),
                user.getStatus(),
                user.getRoles().stream().sorted().toList(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
