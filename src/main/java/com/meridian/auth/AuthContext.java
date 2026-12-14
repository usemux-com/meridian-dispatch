package com.meridian.auth;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class AuthContext {
    private final String tenantId;
    private final String actorId;
    private final AccessRole role;
    private final String correlationId;
    private final Instant issuedAt;

    public AuthContext(
            String tenantId,
            String actorId,
            AccessRole role,
            String correlationId,
            Instant issuedAt) {
        TenantGuard.validateTenantId(tenantId);
        if (actorId == null || actorId.isBlank()) {
            throw new IllegalArgumentException("actorId must not be blank");
        }
        if (correlationId == null || correlationId.isBlank()) {
            throw new IllegalArgumentException("correlationId must not be blank");
        }
        this.tenantId = tenantId;
        this.actorId = actorId;
        this.role = Objects.requireNonNull(role, "role");
        this.correlationId = correlationId;
        this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
    }

    public static AuthContext forTenant(String tenantId, String actorId, AccessRole role) {
        return new AuthContext(
                tenantId,
                actorId,
                role,
                "req-" + UUID.randomUUID().toString().substring(0, 8),
                Instant.now());
    }

    public static AuthContext systemReconciler(String actorId) {
        return new AuthContext(
                "system-internal",
                actorId,
                AccessRole.SYSTEM_RECONCILER,
                "recon-" + UUID.randomUUID().toString().substring(0, 8),
                Instant.now());
    }

    public String tenantId() {
        return tenantId;
    }

    public String actorId() {
        return actorId;
    }

    public AccessRole role() {
        return role;
    }

    public String correlationId() {
        return correlationId;
    }

    public Instant issuedAt() {
        return issuedAt;
    }
}
