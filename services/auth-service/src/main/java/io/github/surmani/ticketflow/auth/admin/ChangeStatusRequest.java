package io.github.surmani.ticketflow.auth.admin;

import io.github.surmani.ticketflow.auth.user.UserStatus;
import jakarta.validation.constraints.NotNull;

/** Body of {@code PUT /api/v1/admin/users/{id}/status}. */
public record ChangeStatusRequest(@NotNull UserStatus status) {}
