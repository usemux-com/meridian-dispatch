package com.meridian.inventory;

import com.meridian.auth.TenantGuard;
import java.util.Objects;

public final class StockKey {
    private final String tenantId;
    private final String warehouseId;
    private final String sku;

    public StockKey(String tenantId, String warehouseId, String sku) {
        TenantGuard.validateTenantId(tenantId);
        if (warehouseId == null || warehouseId.isBlank()) {
            throw new IllegalArgumentException("warehouseId must not be blank");
        }
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("sku must not be blank");
        }
        this.tenantId = tenantId;
        this.warehouseId = warehouseId;
        this.sku = sku;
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof StockKey other)) {
            return false;
        }
        return tenantId.equals(other.tenantId)
                && warehouseId.equals(other.warehouseId)
                && sku.equals(other.sku);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, warehouseId, sku);
    }

    @Override
    public String toString() {
        return tenantId + "/" + warehouseId + "/" + sku;
    }
}
