package io.github.surmani.ticketflow.auth.audit;

import io.github.surmani.ticketflow.auth.admin.AdminPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only access to the audit log. Admins only. */
@RestController
@RequestMapping("/api/v1/admin/audit-events")
@PreAuthorize("hasRole('ADMIN')")
class AuditEventController {

    private final AuditQueryService audit;

    AuditEventController(AuditQueryService audit) {
        this.audit = audit;
    }

    @GetMapping
    AdminPage<AuditEventResponse> search(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) @Size(max = 320) String email,
            @RequestParam(required = false) AuditEventType type,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return AdminPage.of(audit.search(
                userId, email, type, from, to, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"))));
    }
}
