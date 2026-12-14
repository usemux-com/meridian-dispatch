package com.meridian.auth;

import java.util.Objects;
import java.util.regex.Pattern;

public final class TenantGuard {
    private static final Pattern SAFE_TENANT_PATTERN =
            Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9_-]{1,47}$");

    private TenantGuard() {}

    public static void validateTenantId(String tenantId) {
        if (tenantId == null || !SAFE_TENANT_PATTERN.matcher(tenantId).matches()) {
            throw new SecurityException("Invalid tenant identifier: " + tenantId);
        }
        if (tenantId.contains("..") || tenantId.indexOf('/') >= 0 || tenantId.indexOf('\\') >= 0) {
            throw new SecurityException("Disallowed path token in tenant identifier: " + tenantId);
        }
    }

    public static void requireTenantMatch(AuthContext ctx, String targetTenantId) {
        Objects.requireNonNull(ctx, "ctx");
        validateTenantId(targetTenantId);
        if (!ctx.tenantId().equals(targetTenantId)) {
            throw new SecurityException(
                    "Tenant mismatch: caller "
                            + ctx.tenantId()
                            + " cannot access "
                            + targetTenantId);
        }
    }

    public static void requireRole(AuthContext ctx, AccessRole... allowedRoles) {
        Objects.requireNonNull(ctx, "ctx");
        Objects.requireNonNull(allowedRoles, "allowedRoles");
        for (AccessRole allowed : allowedRoles) {
            if (ctx.role() == allowed) {
                return;
            }
        }
        throw new SecurityException(
                "Role " + ctx.role() + " is not permitted for actor " + ctx.actorId());
    }

    public static void requireSystemReconciler(AuthContext ctx) {
        Objects.requireNonNull(ctx, "ctx");
        if (!ctx.role().canSearchAllTenants()) {
            throw new SecurityException(
                    "Global reconciliation requires SYSTEM_RECONCILER role; found " + ctx.role());
        }
    }
}
