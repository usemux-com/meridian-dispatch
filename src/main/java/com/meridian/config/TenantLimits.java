package com.meridian.config;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public final class TenantLimits {
    private final String tenantId;
    private final int maxConcurrentWaves;
    private final int maxBatchSize;
    private final long maxDocumentBytes;
    private final int maxCacheEntries;
    private final int retentionDays;
    private final Set<CarrierTier> allowedTiers;

    public TenantLimits(
            String tenantId,
            int maxConcurrentWaves,
            int maxBatchSize,
            long maxDocumentBytes,
            int maxCacheEntries,
            int retentionDays,
            Set<CarrierTier> allowedTiers) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId must not be blank");
        }
        if (maxConcurrentWaves <= 0) {
            throw new IllegalArgumentException("maxConcurrentWaves must be positive");
        }
        if (maxBatchSize <= 0) {
            throw new IllegalArgumentException("maxBatchSize must be positive");
        }
        if (maxDocumentBytes <= 0) {
            throw new IllegalArgumentException("maxDocumentBytes must be positive");
        }
        if (maxCacheEntries <= 0) {
            throw new IllegalArgumentException("maxCacheEntries must be positive");
        }
        if (retentionDays <= 0 || retentionDays > 3650) {
            throw new IllegalArgumentException("retentionDays out of range: " + retentionDays);
        }
        Objects.requireNonNull(allowedTiers, "allowedTiers");
        if (allowedTiers.isEmpty()) {
            throw new IllegalArgumentException("allowedTiers must not be empty");
        }
        this.tenantId = tenantId;
        this.maxConcurrentWaves = maxConcurrentWaves;
        this.maxBatchSize = maxBatchSize;
        this.maxDocumentBytes = maxDocumentBytes;
        this.maxCacheEntries = maxCacheEntries;
        this.retentionDays = retentionDays;
        this.allowedTiers = Collections.unmodifiableSet(EnumSet.copyOf(allowedTiers));
    }

    public static TenantLimits standardDefaults(String tenantId) {
        return new TenantLimits(
                tenantId,
                4,
                250,
                5L * 1024L * 1024L,
                1024,
                30,
                EnumSet.of(CarrierTier.ECONOMY, CarrierTier.STANDARD, CarrierTier.EXPRESS));
    }

    public static TenantLimits coldChainEnterprise(String tenantId) {
        return new TenantLimits(
                tenantId,
                12,
                1000,
                20L * 1024L * 1024L,
                4096,
                90,
                EnumSet.allOf(CarrierTier.class));
    }

    public String tenantId() {
        return tenantId;
    }

    public int maxConcurrentWaves() {
        return maxConcurrentWaves;
    }

    public int maxBatchSize() {
        return maxBatchSize;
    }

    public long maxDocumentBytes() {
        return maxDocumentBytes;
    }

    public int maxCacheEntries() {
        return maxCacheEntries;
    }

    public int retentionDays() {
        return retentionDays;
    }

    public Set<CarrierTier> allowedTiers() {
        return allowedTiers;
    }

    public boolean allowsTier(CarrierTier tier) {
        Objects.requireNonNull(tier, "tier");
        return allowedTiers.contains(tier);
    }
}
