package com.meridian.api;

import com.meridian.auth.AccessRole;
import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import com.meridian.cache.RoutePlanCache.RoutePlan;
import com.meridian.config.CarrierTier;
import com.meridian.config.DispatchConfig;
import com.meridian.config.TenantLimits;
import com.meridian.inventory.StockAllocator;
import com.meridian.inventory.StockKey;
import com.meridian.metrics.AuditLogEncoder;
import com.meridian.metrics.DispatchMetrics;
import com.meridian.routing.CarrierSelector;
import com.meridian.scheduler.SlaDeadlineCalculator;
import com.meridian.storage.ShipmentRecord;
import com.meridian.storage.ShipmentRepository;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public final class DispatchController {
    private final DispatchConfig config;
    private final StockAllocator stockAllocator;
    private final CarrierSelector carrierSelector;
    private final ShipmentRepository repository;
    private final SlaDeadlineCalculator slaCalculator;
    private final AuditLogEncoder auditLogEncoder;
    private final DispatchMetrics metrics;

    public DispatchController(
            DispatchConfig config,
            StockAllocator stockAllocator,
            CarrierSelector carrierSelector,
            ShipmentRepository repository,
            SlaDeadlineCalculator slaCalculator,
            AuditLogEncoder auditLogEncoder,
            DispatchMetrics metrics) {
        this.config = Objects.requireNonNull(config, "config");
        this.stockAllocator = Objects.requireNonNull(stockAllocator, "stockAllocator");
        this.carrierSelector = Objects.requireNonNull(carrierSelector, "carrierSelector");
        this.repository = Objects.requireNonNull(repository, "repository");
        this.slaCalculator = Objects.requireNonNull(slaCalculator, "slaCalculator");
        this.auditLogEncoder = Objects.requireNonNull(auditLogEncoder, "auditLogEncoder");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
    }

    public Optional<ShipmentRecord> submitDispatch(
            AuthContext ctx,
            String trackingNumber,
            String warehouseId,
            String sku,
            int quantity,
            String originZone,
            String destinationZone,
            CarrierTier requestedTier) {
        Objects.requireNonNull(ctx, "ctx");
        TenantGuard.requireRole(ctx, AccessRole.OPERATOR, AccessRole.DISPATCHER, AccessRole.TENANT_ADMIN);

        StockKey stockKey = new StockKey(ctx.tenantId(), warehouseId, sku);
        boolean reserved = stockAllocator.reserveUnits(stockKey, quantity);
        if (!reserved) {
            metrics.recordReservationRejected();
            return Optional.empty();
        }
        metrics.recordReservationSuccess();

        try {
            RoutePlan plan = carrierSelector.selectPlan(
                    ctx.tenantId(), originZone, destinationZone, sku, quantity, requestedTier);
            TenantLimits limits = config.limitsFor(ctx.tenantId());
            Instant now = Instant.now();
            long expiresAtMs =
                    slaCalculator.computeRetentionExpiryEpochMs(now.toEpochMilli(), limits.retentionDays());
            ShipmentRecord record = new ShipmentRecord(
                    trackingNumber,
                    ctx.tenantId(),
                    warehouseId,
                    sku,
                    quantity,
                    originZone,
                    destinationZone,
                    plan.tier(),
                    plan.carrierCode(),
                    "ALLOCATED",
                    now,
                    Instant.ofEpochMilli(expiresAtMs));
            repository.save(record);
            stockAllocator.commitReserved(stockKey, quantity);
            metrics.recordShipmentDispatched(ctx.tenantId());
            auditLogEncoder.encodeDispatchEvent(ctx, "DISPATCH_ALLOCATED", trackingNumber, plan.carrierCode());
            metrics.recordAuditEncoded();
            return Optional.of(record);
        } catch (RuntimeException ex) {
            stockAllocator.releaseUnits(stockKey, quantity);
            throw ex;
        }
    }
}
