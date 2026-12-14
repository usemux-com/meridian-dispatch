package com.meridian.config;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class DispatchConfig {
    private final String warehouseRegion;
    private final int workerThreads;
    private final Path documentRoot;
    private final Path templateRoot;
    private final Path archiveRoot;
    private final Map<String, TenantLimits> tenantLimitsById;
    private final TenantLimits fallbackLimits;

    public DispatchConfig(
            String warehouseRegion,
            int workerThreads,
            Path documentRoot,
            Path templateRoot,
            Path archiveRoot,
            Map<String, TenantLimits> tenantLimitsById,
            TenantLimits fallbackLimits) {
        if (warehouseRegion == null || warehouseRegion.isBlank()) {
            throw new IllegalArgumentException("warehouseRegion must not be blank");
        }
        if (workerThreads < 1 || workerThreads > 128) {
            throw new IllegalArgumentException("workerThreads out of bounds: " + workerThreads);
        }
        this.warehouseRegion = warehouseRegion;
        this.workerThreads = workerThreads;
        this.documentRoot = Objects.requireNonNull(documentRoot, "documentRoot").toAbsolutePath().normalize();
        this.templateRoot = Objects.requireNonNull(templateRoot, "templateRoot").toAbsolutePath().normalize();
        this.archiveRoot = Objects.requireNonNull(archiveRoot, "archiveRoot").toAbsolutePath().normalize();
        Objects.requireNonNull(tenantLimitsById, "tenantLimitsById");
        this.tenantLimitsById = Collections.unmodifiableMap(new LinkedHashMap<>(tenantLimitsById));
        this.fallbackLimits = Objects.requireNonNull(fallbackLimits, "fallbackLimits");
    }

    public static DispatchConfig defaultConfig(Path storageRoot) {
        Path normalized = Objects.requireNonNull(storageRoot, "storageRoot").toAbsolutePath().normalize();
        Map<String, TenantLimits> limits = new LinkedHashMap<>();
        limits.put("tenant-alpha", TenantLimits.coldChainEnterprise("tenant-alpha"));
        limits.put("tenant-beta", TenantLimits.standardDefaults("tenant-beta"));
        limits.put("tenant-nordic", TenantLimits.coldChainEnterprise("tenant-nordic"));
        return new DispatchConfig(
                "US-EAST",
                8,
                normalized.resolve("documents"),
                normalized.resolve("templates"),
                normalized.resolve("archives"),
                limits,
                TenantLimits.standardDefaults("default"));
    }

    public String warehouseRegion() {
        return warehouseRegion;
    }

    public int workerThreads() {
        return workerThreads;
    }

    public Path documentRoot() {
        return documentRoot;
    }

    public Path templateRoot() {
        return templateRoot;
    }

    public Path archiveRoot() {
        return archiveRoot;
    }

    public TenantLimits limitsFor(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return fallbackLimits;
        }
        TenantLimits configured = tenantLimitsById.get(tenantId);
        return configured != null ? configured : fallbackLimits;
    }

    public Set<String> registeredTenants() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(tenantLimitsById.keySet()));
    }
}
