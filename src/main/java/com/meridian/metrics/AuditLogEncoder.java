package com.meridian.metrics;

import com.meridian.auth.AuthContext;
import java.util.Objects;

public final class AuditLogEncoder {
    private static final ThreadLocal<StringBuilder> SCRATCH =
            ThreadLocal.withInitial(() -> new StringBuilder(256));

    public String encodeDispatchEvent(
            AuthContext ctx,
            String action,
            String trackingNumber,
            String detail) {
        Objects.requireNonNull(ctx, "ctx");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(trackingNumber, "trackingNumber");
        Objects.requireNonNull(detail, "detail");

        StringBuilder buf = SCRATCH.get();
        try {
            buf.setLength(0);
            buf.append("ts=").append(ctx.issuedAt());
            buf.append(" tenant=").append(sanitize(ctx.tenantId()));
            buf.append(" actor=").append(sanitize(ctx.actorId()));
            buf.append(" role=").append(ctx.role().name());
            buf.append(" corr=").append(sanitize(ctx.correlationId()));
            buf.append(" action=").append(sanitize(action));
            buf.append(" tracking=").append(sanitize(trackingNumber));
            buf.append(" detail=").append(sanitize(detail));
            return buf.toString();
        } finally {
            buf.setLength(0);
            SCRATCH.remove();
        }
    }

    private static String sanitize(String value) {
        return value.replace('\n', ' ').replace('\r', ' ').replace('|', '/');
    }
}
