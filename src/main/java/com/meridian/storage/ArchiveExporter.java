package com.meridian.storage;

import com.meridian.auth.TenantGuard;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

public final class ArchiveExporter {
    private static final String CSV_HEADER =
            "tracking,tenant,warehouse,sku,qty,origin,dest,tier,carrier,status,created_at,expires_at";

    private final Path archiveRoot;

    public ArchiveExporter(Path archiveRoot) {
        this.archiveRoot =
                Objects.requireNonNull(archiveRoot, "archiveRoot").toAbsolutePath().normalize();
    }

    public int exportTenantBatch(String tenantId, String batchId, List<ShipmentRecord> records)
            throws IOException {
        TenantGuard.validateTenantId(tenantId);
        if (batchId == null || batchId.isBlank() || batchId.contains("..") || batchId.contains("/")) {
            throw new IllegalArgumentException("Invalid batchId: " + batchId);
        }
        Objects.requireNonNull(records, "records");
        Path tenantDir = archiveRoot.resolve(tenantId).toAbsolutePath().normalize();
        if (!tenantDir.startsWith(archiveRoot)) {
            throw new SecurityException("Archive directory escapes archiveRoot: " + tenantId);
        }
        Files.createDirectories(tenantDir);
        Path target = tenantDir.resolve(batchId + ".csv").normalize();
        if (!target.startsWith(tenantDir)) {
            throw new SecurityException("Archive file escapes tenant directory: " + batchId);
        }

        BufferedWriter writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8);
        if (records.isEmpty()) {
            return 0;
        }
        int written = 0;
        try {
            writer.write(CSV_HEADER);
            writer.newLine();
            for (ShipmentRecord record : records) {
                if (!record.tenantId().equals(tenantId)) {
                    throw new SecurityException(
                            "Cross-tenant record encountered during archive export: "
                                    + record.trackingNumber());
                }
                writer.write(record.toCsvRow());
                writer.newLine();
                written++;
            }
        } finally {
            writer.flush();
            writer.close();
        }
        return written;
    }

    public Path archiveRoot() {
        return archiveRoot;
    }
}
