package com.meridian.storage;

import com.meridian.auth.TenantGuard;
import com.meridian.config.CarrierTier;
import java.time.Instant;
import java.util.Objects;

public final class ShipmentRecord {
    private final String trackingNumber;
    private final String tenantId;
    private final String warehouseId;
    private final String sku;
    private final int quantity;
    private final String originZone;
    private final String destinationZone;
    private final CarrierTier tier;
    private final String carrierCode;
    private final String status;
    private final Instant createdAt;
    private final Instant expiresAt;

    public ShipmentRecord(
            String trackingNumber,
            String tenantId,
            String warehouseId,
            String sku,
            int quantity,
            String originZone,
            String destinationZone,
            CarrierTier tier,
            String carrierCode,
            String status,
            Instant createdAt,
            Instant expiresAt) {
        if (trackingNumber == null || trackingNumber.isBlank()) {
            throw new IllegalArgumentException("trackingNumber must not be blank");
        }
        TenantGuard.validateTenantId(tenantId);
        if (warehouseId == null || warehouseId.isBlank()) {
            throw new IllegalArgumentException("warehouseId must not be blank");
        }
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("sku must not be blank");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        this.trackingNumber = trackingNumber;
        this.tenantId = tenantId;
        this.warehouseId = warehouseId;
        this.sku = sku;
        this.quantity = quantity;
        this.originZone = Objects.requireNonNull(originZone, "originZone");
        this.destinationZone = Objects.requireNonNull(destinationZone, "destinationZone");
        this.tier = Objects.requireNonNull(tier, "tier");
        this.carrierCode = Objects.requireNonNull(carrierCode, "carrierCode");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public String trackingNumber() {
        return trackingNumber;
    }

    public String tenantId() {
        return tenantId;
    }

    public String warehouseId() {
        return warehouseId;
    }

    public String sku() {
        return sku;
    }

    public int quantity() {
        return quantity;
    }

    public String originZone() {
        return originZone;
    }

    public String destinationZone() {
        return destinationZone;
    }

    public CarrierTier tier() {
        return tier;
    }

    public String carrierCode() {
        return carrierCode;
    }

    public String status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public ShipmentRecord withStatus(String nextStatus) {
        return new ShipmentRecord(
                trackingNumber,
                tenantId,
                warehouseId,
                sku,
                quantity,
                originZone,
                destinationZone,
                tier,
                carrierCode,
                nextStatus,
                createdAt,
                expiresAt);
    }

    public String toCsvRow() {
        return String.join(
                ",",
                trackingNumber,
                tenantId,
                warehouseId,
                sku,
                Integer.toString(quantity),
                originZone,
                destinationZone,
                tier.name(),
                carrierCode,
                status,
                createdAt.toString(),
                expiresAt.toString());
    }
}
