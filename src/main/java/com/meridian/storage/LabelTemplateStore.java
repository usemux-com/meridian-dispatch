package com.meridian.storage;

import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public final class LabelTemplateStore {
    private final Path templateRoot;

    public LabelTemplateStore(Path templateRoot) {
        this.templateRoot =
                Objects.requireNonNull(templateRoot, "templateRoot").toAbsolutePath().normalize();
    }

    public void writeTemplate(String tenantId, String templateName, String content)
            throws IOException {
        TenantGuard.validateTenantId(tenantId);
        Objects.requireNonNull(content, "content");
        Path tenantRoot = templateRoot.resolve(tenantId).toAbsolutePath().normalize();
        Path target = tenantRoot.resolve(templateName).normalize();
        if (!target.startsWith(tenantRoot)) {
            throw new SecurityException("Template path escapes tenant root: " + templateName);
        }
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(target, content, StandardCharsets.UTF_8);
    }

    public String readTemplate(AuthContext ctx, String templateName) throws IOException {
        Objects.requireNonNull(ctx, "ctx");
        TenantGuard.validateTenantId(ctx.tenantId());
        if (templateName == null || templateName.isBlank()) {
            throw new IllegalArgumentException("templateName must not be blank");
        }
        Path tenantRoot = templateRoot.resolve(ctx.tenantId()).toAbsolutePath().normalize();
        Path target = tenantRoot.resolve(templateName).normalize();
        if (!target.startsWith(tenantRoot)) {
            throw new SecurityException("Template path escapes tenant root: " + templateName);
        }
        if (Files.isSymbolicLink(tenantRoot) || Files.isSymbolicLink(target)) {
            throw new SecurityException("Symbolic links are disallowed for templates: " + templateName);
        }
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new IOException("Label template not found: " + templateName);
        }
        return Files.readString(target, StandardCharsets.UTF_8);
    }

    public Path templateRoot() {
        return templateRoot;
    }
}
