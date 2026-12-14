package com.meridian.api;

import com.meridian.auth.AccessRole;
import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import com.meridian.config.DispatchConfig;
import com.meridian.config.TenantLimits;
import com.meridian.storage.DocumentStore;
import java.io.IOException;
import java.util.Objects;

public final class PackingSlipHandler {
    private final DocumentStore documentStore;
    private final DispatchConfig config;

    public PackingSlipHandler(DocumentStore documentStore, DispatchConfig config) {
        this.documentStore = Objects.requireNonNull(documentStore, "documentStore");
        this.config = Objects.requireNonNull(config, "config");
    }

    public void uploadPackingSlip(AuthContext ctx, String slipName, byte[] content) throws IOException {
        Objects.requireNonNull(ctx, "ctx");
        TenantGuard.requireRole(ctx, AccessRole.OPERATOR, AccessRole.DISPATCHER, AccessRole.TENANT_ADMIN);
        TenantLimits limits = config.limitsFor(ctx.tenantId());
        documentStore.writePackingSlip(ctx.tenantId(), slipName, content, limits.maxDocumentBytes());
    }

    public byte[] downloadPackingSlip(AuthContext ctx, String slipName) throws IOException {
        Objects.requireNonNull(ctx, "ctx");
        if (!ctx.role().canReadDocuments()) {
            throw new SecurityException("Role " + ctx.role() + " cannot read packing slips");
        }
        return documentStore.readPackingSlip(ctx.tenantId(), slipName);
    }
}
