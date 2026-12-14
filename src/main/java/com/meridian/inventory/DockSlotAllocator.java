package com.meridian.inventory;

import com.meridian.auth.TenantGuard;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DockSlotAllocator {
    public static final class DockAssignment {
        private final String dockKey;
        private final String tenantId;
        private final String shipmentId;
        private final Instant claimedAt;
        private final int priorityWeight;

        public DockAssignment(
                String dockKey,
                String tenantId,
                String shipmentId,
                Instant claimedAt,
                int priorityWeight) {
            this.dockKey = Objects.requireNonNull(dockKey, "dockKey");
            this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
            this.shipmentId = Objects.requireNonNull(shipmentId, "shipmentId");
            this.claimedAt = Objects.requireNonNull(claimedAt, "claimedAt");
            this.priorityWeight = priorityWeight;
        }

        public String dockKey() {
            return dockKey;
        }

        public String tenantId() {
            return tenantId;
        }

        public String shipmentId() {
            return shipmentId;
        }

        public Instant claimedAt() {
            return claimedAt;
        }

        public int priorityWeight() {
            return priorityWeight;
        }
    }

    private final ConcurrentHashMap<String, DockAssignment> slots = new ConcurrentHashMap<>();

    public static String formatDockKey(String warehouseId, int dockNumber, String windowSlot) {
        if (warehouseId == null || warehouseId.isBlank()) {
            throw new IllegalArgumentException("warehouseId must not be blank");
        }
        if (dockNumber <= 0) {
            throw new IllegalArgumentException("dockNumber must be positive");
        }
        if (windowSlot == null || windowSlot.isBlank()) {
            throw new IllegalArgumentException("windowSlot must not be blank");
        }
        return warehouseId + ":D" + dockNumber + ":" + windowSlot;
    }

    public boolean claimSlot(
            String dockKey,
            String tenantId,
            String shipmentId,
            Instant claimedAt,
            int priorityWeight) {
        Objects.requireNonNull(dockKey, "dockKey");
        TenantGuard.validateTenantId(tenantId);
        if (shipmentId == null || shipmentId.isBlank()) {
            throw new IllegalArgumentException("shipmentId must not be blank");
        }
        Objects.requireNonNull(claimedAt, "claimedAt");
        AtomicBoolean claimed = new AtomicBoolean(false);
        slots.compute(dockKey, (key, existing) -> {
            if (existing != null) {
                return existing;
            }
            claimed.set(true);
            return new DockAssignment(key, tenantId, shipmentId, claimedAt, priorityWeight);
        });
        return claimed.get();
    }

    public boolean releaseSlot(String dockKey, String tenantId, String shipmentId) {
        Objects.requireNonNull(dockKey, "dockKey");
        TenantGuard.validateTenantId(tenantId);
        Objects.requireNonNull(shipmentId, "shipmentId");
        AtomicBoolean released = new AtomicBoolean(false);
        slots.compute(dockKey, (key, existing) -> {
            if (existing == null) {
                return null;
            }
            if (!existing.tenantId().equals(tenantId) || !existing.shipmentId().equals(shipmentId)) {
                return existing;
            }
            released.set(true);
            return null;
        });
        return released.get();
    }

    public Optional<DockAssignment> getAssignment(String dockKey) {
        Objects.requireNonNull(dockKey, "dockKey");
        return Optional.ofNullable(slots.get(dockKey));
    }

    public long activeSlotCountForTenant(String tenantId) {
        TenantGuard.validateTenantId(tenantId);
        return slots.values().stream()
                .filter(assignment -> assignment.tenantId().equals(tenantId))
                .count();
    }
}
