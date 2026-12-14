package com.meridian.routing;

import com.meridian.auth.TenantGuard;
import com.meridian.config.CarrierTier;
import java.util.Objects;

public final class RouteKey {
    private final String tenantId;
    private final String originZone;
    private final String destinationZone;
    private final CarrierTier tier;

    public RouteKey(
            String tenantId,
            String originZone,
            String destinationZone,
            CarrierTier tier) {
        TenantGuard.validateTenantId(tenantId);
        if (originZone == null || originZone.isBlank()) {
            throw new IllegalArgumentException("originZone must not be blank");
        }
        if (destinationZone == null || destinationZone.isBlank()) {
            throw new IllegalArgumentException("destinationZone must not be blank");
        }
        this.tenantId = tenantId;
        this.originZone = originZone;
        this.destinationZone = destinationZone;
        this.tier = Objects.requireNonNull(tier, "tier");
    }

    public String tenantId() {
        return tenantId;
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

    public String pairCode() {
        return originZone + "->" + destinationZone;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RouteKey other)) {
            return false;
        }
        return tenantId.equals(other.tenantId)
                && originZone.equals(other.originZone)
                && destinationZone.equals(other.destinationZone)
                && tier == other.tier;
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, originZone, destinationZone, tier);
    }

    @Override
    public String toString() {
        return tenantId + ":" + originZone + "->" + destinationZone + ":" + tier;
    }
}
