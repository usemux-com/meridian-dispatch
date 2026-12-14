package com.meridian.api;

import com.meridian.auth.AccessRole;
import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import com.meridian.storage.ShipmentRecord;
import com.meridian.storage.ShipmentRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class ShipmentSearchService {
    private final ShipmentRepository repository;

    public ShipmentSearchService(ShipmentRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    public Optional<ShipmentRecord> findByTrackingNumber(AuthContext ctx, String trackingNumber) {
        Objects.requireNonNull(ctx, "ctx");
        TenantGuard.requireRole(ctx, AccessRole.OPERATOR, AccessRole.DISPATCHER, AccessRole.TENANT_ADMIN);
        return repository.findByTrackingForTenant(ctx.tenantId(), trackingNumber);
    }

    public List<ShipmentRecord> listTenantShipments(AuthContext ctx) {
        Objects.requireNonNull(ctx, "ctx");
        TenantGuard.requireRole(ctx, AccessRole.OPERATOR, AccessRole.DISPATCHER, AccessRole.TENANT_ADMIN);
        return repository.listByTenant(ctx.tenantId());
    }
}
