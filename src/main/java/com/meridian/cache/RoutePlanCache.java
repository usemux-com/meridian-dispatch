package com.meridian.cache;

import com.meridian.config.CarrierTier;
import com.meridian.config.DispatchConfig;
import com.meridian.routing.ColdChainRouteKey;
import com.meridian.routing.RouteKey;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class RoutePlanCache {
    public static final class RoutePlan {
        private final String carrierCode;
        private final CarrierTier tier;
        private final int estimatedHours;
        private final boolean coldChainVerified;
        private final String matrixVersion;
        private final Instant cachedAt;

        public RoutePlan(
                String carrierCode,
                CarrierTier tier,
                int estimatedHours,
                boolean coldChainVerified,
                String matrixVersion,
                Instant cachedAt) {
            this.carrierCode = Objects.requireNonNull(carrierCode, "carrierCode");
            this.tier = Objects.requireNonNull(tier, "tier");
            this.estimatedHours = estimatedHours;
            this.coldChainVerified = coldChainVerified;
            this.matrixVersion = Objects.requireNonNull(matrixVersion, "matrixVersion");
            this.cachedAt = Objects.requireNonNull(cachedAt, "cachedAt");
        }

        public String carrierCode() {
            return carrierCode;
        }

        public CarrierTier tier() {
            return tier;
        }

        public int estimatedHours() {
            return estimatedHours;
        }

        public boolean coldChainVerified() {
            return coldChainVerified;
        }

        public String matrixVersion() {
            return matrixVersion;
        }

        public Instant cachedAt() {
            return cachedAt;
        }
    }

    private final DispatchConfig config;
    private final TenantCacheStats stats;
    private final ConcurrentHashMap<RouteKey, RoutePlan> standardPlans = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<ColdChainRouteKey, RoutePlan> coldChainPlans = new ConcurrentHashMap<>();

    public RoutePlanCache(DispatchConfig config, TenantCacheStats stats) {
        this.config = Objects.requireNonNull(config, "config");
        this.stats = Objects.requireNonNull(stats, "stats");
    }

    public Optional<RoutePlan> getStandard(RouteKey key) {
        Objects.requireNonNull(key, "key");
        RoutePlan plan = standardPlans.get(key);
        if (plan != null) {
            stats.recordHit(key.tenantId());
            return Optional.of(plan);
        }
        stats.recordMiss(key.tenantId());
        return Optional.empty();
    }

    public void putStandard(RouteKey key, RoutePlan plan) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(plan, "plan");
        enforceTenantCap(key.tenantId(), standardPlans);
        standardPlans.put(key, plan);
        stats.recordStore(key.tenantId());
    }

    public Optional<RoutePlan> getColdChain(ColdChainRouteKey key) {
        Objects.requireNonNull(key, "key");
        RoutePlan plan = coldChainPlans.get(key);
        if (plan != null) {
            stats.recordHit(key.tenantId());
            return Optional.of(plan);
        }
        stats.recordMiss(key.tenantId());
        return Optional.empty();
    }

    public void putColdChain(ColdChainRouteKey key, RoutePlan plan) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(plan, "plan");
        enforceColdChainCap(key.tenantId());
        coldChainPlans.put(key, plan);
        stats.recordStore(key.tenantId());
    }

    private void enforceTenantCap(String tenantId, ConcurrentHashMap<RouteKey, RoutePlan> map) {
        int cap = config.limitsFor(tenantId).maxCacheEntries();
        long count = map.keySet().stream().filter(k -> k.tenantId().equals(tenantId)).count();
        if (count >= cap) {
            map.keySet().removeIf(k -> k.tenantId().equals(tenantId));
            stats.recordEviction(tenantId);
        }
    }

    private void enforceColdChainCap(String tenantId) {
        int cap = config.limitsFor(tenantId).maxCacheEntries();
        long count = coldChainPlans.keySet().stream().filter(k -> k.tenantId().equals(tenantId)).count();
        if (count >= cap) {
            coldChainPlans.keySet().removeIf(k -> k.tenantId().equals(tenantId));
            stats.recordEviction(tenantId);
        }
    }

    public int standardEntryCount() {
        return standardPlans.size();
    }

    public int coldChainEntryCount() {
        return coldChainPlans.size();
    }

    public TenantCacheStats stats() {
        return stats;
    }

    public void invalidateAll() {
        standardPlans.clear();
        coldChainPlans.clear();
    }
}
