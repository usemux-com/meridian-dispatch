package com.meridian.storage;

import com.meridian.auth.TenantGuard;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public final class DocumentStore {
    private final Path baseDir;

    public DocumentStore(Path baseDir) {
        this.baseDir = Objects.requireNonNull(baseDir, "baseDir").toAbsolutePath().normalize();
    }

    public Path resolveSlipPath(String tenantId, String slipName) {
        TenantGuard.validateTenantId(tenantId);
        if (slipName == null || slipName.isBlank()) {
            throw new IllegalArgumentException("slipName must not be blank");
        }
        Path tenantRoot = baseDir.resolve(tenantId).toAbsolutePath().normalize();
        Path target = tenantRoot.resolve(slipName).normalize();
        if (!target.startsWith(tenantRoot)) {
            throw new SecurityException("Packing slip path escapes tenant directory: " + slipName);
        }
        if (Files.isSymbolicLink(tenantRoot) || Files.isSymbolicLink(target)) {
            throw new SecurityException("Symbolic links are disallowed in document store: " + slipName);
        }
        return target;
    }

    public void writePackingSlip(String tenantId, String slipName, byte[] payload, long maxBytes)
            throws IOException {
        Objects.requireNonNull(payload, "payload");
        if (payload.length > maxBytes) {
            throw new IllegalArgumentException(
                    "Packing slip exceeds tenant size limit: " + payload.length + " > " + maxBytes);
        }
        Path target = resolveSlipPath(tenantId, slipName);
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(target, payload);
    }

    public byte[] readPackingSlip(String tenantId, String slipName) throws IOException {
        Path target = resolveSlipPath(tenantId, slipName);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new IOException("Packing slip not found: " + slipName);
        }
        return Files.readAllBytes(target);
    }

    public Path baseDir() {
        return baseDir;
    }
}
