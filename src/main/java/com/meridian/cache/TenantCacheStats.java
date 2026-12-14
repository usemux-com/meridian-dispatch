package com.meridian.cache;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

public final class TenantCacheStats {
    private static final class Counters {
        final LongAdder hits = new LongAdder();
        final LongAdder misses = new LongAdder();
        final LongAdder stores = new LongAdder();
        final LongAdder evictions = new LongAdder();
    }

    private final ConcurrentHashMap<String, Counters> byTenant = new ConcurrentHashMap<>();

    private Counters countersFor(String tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        return byTenant.computeIfAbsent(tenantId, k -> new Counters());
    }

    public void recordHit(String tenantId) {
        countersFor(tenantId).hits.increment();
    }

    public void recordMiss(String tenantId) {
        countersFor(tenantId).misses.increment();
    }

    public void recordStore(String tenantId) {
        countersFor(tenantId).stores.increment();
    }

    public void recordEviction(String tenantId) {
        countersFor(tenantId).evictions.increment();
    }

    public long hits(String tenantId) {
        Counters c = byTenant.get(tenantId);
        return c == null ? 0L : c.hits.sum();
    }

    public long misses(String tenantId) {
        Counters c = byTenant.get(tenantId);
        return c == null ? 0L : c.misses.sum();
    }

    public long stores(String tenantId) {
        Counters c = byTenant.get(tenantId);
        return c == null ? 0L : c.stores.sum();
    }

    public long evictions(String tenantId) {
        Counters c = byTenant.get(tenantId);
        return c == null ? 0L : c.evictions.sum();
    }

    public double hitRate(String tenantId) {
        long h = hits(tenantId);
        long total = h + misses(tenantId);
        return total == 0L ? 0.0 : ((double) h) / ((double) total);
    }
}
