package com.meridian.inventory;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class StockAllocator {
    private final ConcurrentHashMap<StockKey, Integer> availableUnits = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<StockKey, Integer> reservedUnits = new ConcurrentHashMap<>();

    public void seedStock(StockKey key, int units) {
        Objects.requireNonNull(key, "key");
        if (units < 0) {
            throw new IllegalArgumentException("units must be non-negative");
        }
        availableUnits.merge(key, units, Integer::sum);
    }

    public boolean reserveUnits(StockKey key, int quantity) {
        Objects.requireNonNull(key, "key");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        int avail = availableUnits.getOrDefault(key, 0);
        if (avail < quantity) {
            return false;
        }
        availableUnits.put(key, avail - quantity);
        reservedUnits.merge(key, quantity, Integer::sum);
        return true;
    }

    public void releaseUnits(StockKey key, int quantity) {
        Objects.requireNonNull(key, "key");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        AtomicBoolean released = new AtomicBoolean(false);
        reservedUnits.compute(key, (k, current) -> {
            int held = current == null ? 0 : current;
            if (held < quantity) {
                throw new IllegalStateException("Cannot release more units than reserved for " + key);
            }
            released.set(true);
            return held - quantity;
        });
        if (released.get()) {
            availableUnits.merge(key, quantity, Integer::sum);
        }
    }

    public void commitReserved(StockKey key, int quantity) {
        Objects.requireNonNull(key, "key");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        reservedUnits.compute(key, (k, current) -> {
            int held = current == null ? 0 : current;
            if (held < quantity) {
                throw new IllegalStateException("Insufficient reserved units for " + key);
            }
            return held - quantity;
        });
    }

    public int getAvailable(StockKey key) {
        Objects.requireNonNull(key, "key");
        return availableUnits.getOrDefault(key, 0);
    }

    public int getReserved(StockKey key) {
        Objects.requireNonNull(key, "key");
        return reservedUnits.getOrDefault(key, 0);
    }

    public Map<String, Integer> snapshotTenantStock(String tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        Map<String, Integer> totals = new HashMap<>();
        for (Map.Entry<StockKey, Integer> entry : availableUnits.entrySet()) {
            if (entry.getKey().tenantId().equals(tenantId)) {
                totals.merge(entry.getKey().sku(), entry.getValue(), Integer::sum);
            }
        }
        return Collections.unmodifiableMap(totals);
    }
}
