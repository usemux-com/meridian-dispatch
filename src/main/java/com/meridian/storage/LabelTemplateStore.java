package com.meridian.storage;

import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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
        Path target = resolveConfinedTarget(tenantRoot, templateName);
        rejectSymlinksAlongPath(tenantRoot, target);
        Path parent = target.getParent();
        if (parent == null) {
            throw new SecurityException("Template path has no parent directory: " + templateName);
        }
        byte[] encoded = encodeUtf8Strict(content);
        Files.createDirectories(parent);
        rejectSymlinksAlongPath(tenantRoot, target);
        Path realTenantRoot = tenantRoot.toRealPath();
        Path realParent = parent.toRealPath();
        if (!realParent.startsWith(realTenantRoot)) {
            throw new SecurityException(
                    "Template directory escapes tenant root: " + templateName);
        }
        if (Files.isSymbolicLink(target)) {
            throw new SecurityException(
                    "Symbolic links are disallowed for templates: " + templateName);
        }
        try (OutputStream out =
                Files.newOutputStream(
                        target,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE,
                        LinkOption.NOFOLLOW_LINKS)) {
            out.write(encoded);
        }
    }

    public String readTemplate(AuthContext ctx, String templateName) throws IOException {
        Objects.requireNonNull(ctx, "ctx");
        TenantGuard.validateTenantId(ctx.tenantId());
        Path tenantRoot = templateRoot.resolve(ctx.tenantId()).toAbsolutePath().normalize();
        Path target = resolveConfinedTarget(tenantRoot, templateName);
        rejectSymlinksAlongPath(tenantRoot, target);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Label template not found: " + templateName);
        }
        Path realTenantRoot = tenantRoot.toRealPath();
        Path realTarget = target.toRealPath();
        if (!realTarget.startsWith(realTenantRoot)) {
            throw new SecurityException("Template path escapes tenant root: " + templateName);
        }
        try (InputStream in = Files.newInputStream(realTarget, LinkOption.NOFOLLOW_LINKS)) {
            return decodeUtf8Strict(in.readAllBytes());
        }
    }

    private static byte[] encodeUtf8Strict(String content) throws IOException {
        CharsetEncoder encoder =
                StandardCharsets.UTF_8
                        .newEncoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer buf = encoder.encode(CharBuffer.wrap(content));
        byte[] bytes = new byte[buf.remaining()];
        buf.get(bytes);
        return bytes;
    }

    private static String decodeUtf8Strict(byte[] bytes) throws IOException {
        CharsetDecoder decoder =
                StandardCharsets.UTF_8
                        .newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT);
        return decoder.decode(ByteBuffer.wrap(bytes)).toString();
    }

    private Path resolveConfinedTarget(Path tenantRoot, String templateName) {
        if (templateName == null || templateName.isBlank()) {
            throw new IllegalArgumentException("templateName must not be blank");
        }
        if (templateName.indexOf('\\') >= 0 || templateName.indexOf('\0') >= 0) {
            throw new SecurityException(
                    "Disallowed path character in templateName: " + templateName);
        }
        Path relative = Path.of(templateName);
        if (relative.isAbsolute()) {
            throw new SecurityException(
                    "Absolute template paths are disallowed: " + templateName);
        }
        for (Path segment : relative) {
            if ("..".equals(segment.toString())) {
                throw new SecurityException("Template path escapes tenant root: " + templateName);
            }
        }
        Path target = tenantRoot.resolve(relative).normalize();
        if (!target.startsWith(tenantRoot) || target.equals(tenantRoot)) {
            throw new SecurityException("Template path escapes tenant root: " + templateName);
        }
        return target;
    }

    private void rejectSymlinksAlongPath(Path root, Path target) {
        if (Files.isSymbolicLink(templateRoot) || Files.isSymbolicLink(root)) {
            throw new SecurityException("Symbolic links are disallowed in template root");
        }
        Path relative = root.relativize(target);
        Path cursor = root;
        for (Path segment : relative) {
            cursor = cursor.resolve(segment);
            if (Files.isSymbolicLink(cursor)) {
                throw new SecurityException(
                        "Symbolic links are disallowed for templates: " + relative);
            }
        }
    }

    public Path templateRoot() {
        return templateRoot;
    }
}
