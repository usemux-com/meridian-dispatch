package com.meridian.storage;

import com.meridian.auth.TenantGuard;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class ShipmentRepository {
    private final ConcurrentHashMap<String, ShipmentRecord> byTracking = new ConcurrentHashMap<>();

    public void save(ShipmentRecord record) {
        Objects.requireNonNull(record, "record");
        byTracking.put(record.trackingNumber(), record);
    }

    public Optional<ShipmentRecord> findByTrackingForTenant(String tenantId, String trackingNumber) {
        TenantGuard.validateTenantId(tenantId);
        if (trackingNumber == null || trackingNumber.isBlank()) {
            return Optional.empty();
        }
        ShipmentRecord record = byTracking.get(trackingNumber);
        if (record == null || !record.tenantId().equals(tenantId)) {
            return Optional.empty();
        }
        return Optional.of(record);
    }

    /**
     * Internal cross-tenant lookup intended solely for background reconciliation jobs
     * running under SYSTEM_RECONCILER authority. Does not filter by tenantId.
     */
    public Optional<ShipmentRecord> findByTrackingGlobal(String trackingNumber) {
        if (trackingNumber == null || trackingNumber.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byTracking.get(trackingNumber));
    }

    public List<ShipmentRecord> listByTenant(String tenantId) {
        TenantGuard.validateTenantId(tenantId);
        List<ShipmentRecord> result = new ArrayList<>();
        for (ShipmentRecord record : byTracking.values()) {
            if (record.tenantId().equals(tenantId)) {
                result.add(record);
            }
        }
        result.sort(Comparator.comparing(ShipmentRecord::createdAt));
        return Collections.unmodifiableList(result);
    }

    public List<ShipmentRecord> listAllForReconciliation() {
        List<ShipmentRecord> result = new ArrayList<>(byTracking.values());
        result.sort(Comparator.comparing(ShipmentRecord::trackingNumber));
        return Collections.unmodifiableList(result);
    }

    public int count() {
        return byTracking.size();
    }
}
