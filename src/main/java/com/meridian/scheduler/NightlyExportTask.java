package com.meridian.scheduler;

import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import com.meridian.config.DispatchConfig;
import com.meridian.metrics.DispatchMetrics;
import com.meridian.storage.ArchiveExporter;
import com.meridian.storage.ShipmentRecord;
import com.meridian.storage.ShipmentRepository;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class NightlyExportTask {
    private final DispatchConfig config;
    private final ShipmentRepository repository;
    private final ArchiveExporter exporter;
    private final DispatchMetrics metrics;

    public NightlyExportTask(
            DispatchConfig config,
            ShipmentRepository repository,
            ArchiveExporter exporter,
            DispatchMetrics metrics) {
        this.config = Objects.requireNonNull(config, "config");
        this.repository = Objects.requireNonNull(repository, "repository");
        this.exporter = Objects.requireNonNull(exporter, "exporter");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
    }

    public Map<String, Integer> runNightlyCycle(AuthContext systemCtx, String cycleId)
            throws IOException {
        TenantGuard.requireSystemReconciler(systemCtx);
        if (cycleId == null || cycleId.isBlank()) {
            throw new IllegalArgumentException("cycleId must not be blank");
        }
        Map<String, Integer> exportedByTenant = new LinkedHashMap<>();
        for (String tenantId : config.registeredTenants()) {
            List<ShipmentRecord> records = repository.listByTenant(tenantId);
            int exported = exporter.exportTenantBatch(tenantId, cycleId, records);
            exportedByTenant.put(tenantId, exported);
            metrics.recordArchiveExported(exported);
        }
        return exportedByTenant;
    }
}
