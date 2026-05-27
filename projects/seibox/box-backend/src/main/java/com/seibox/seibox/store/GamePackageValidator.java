package com.seibox.seibox.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.seibox.seibox.storage.FileHashUtil;
import com.seibox.seibox.store.dto.GameManifest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Game package validator.
 */
@Component
public class GamePackageValidator {

    private static final Logger log = LoggerFactory.getLogger(GamePackageValidator.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final long MAX_UNCOMPRESSED_ENTRY_MB = 50;
    private static final long MAX_UNCOMPRESSED_ENTRY_BYTES = MAX_UNCOMPRESSED_ENTRY_MB * 1024 * 1024;

    public record ValidationResult(
            String sha256,
            GameManifest manifest,
            long totalSizeBytes,
            Set<String> zipEntries
    ) {}

    public ValidationResult validate(Path zipPath, String expectedVersion) {
        String sha256 = FileHashUtil.sha256(zipPath);

        Set<String> rawEntries = new HashSet<>();
        List<String> fileEntries = new ArrayList<>();
        Map<String, byte[]> manifestCandidates = new LinkedHashMap<>();
        long totalSize = 0;

        try (ZipInputStream zis = new ZipInputStream(
                new BufferedInputStream(Files.newInputStream(zipPath)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String normalizedName = normalizeZipEntryName(entry.getName());
                rawEntries.add(normalizedName);

                if (!entry.isDirectory()) {
                    fileEntries.add(normalizedName);
                    boolean captureManifest = isManifestCandidate(normalizedName);
                    EntryReadResult entryContent = readEntryContent(
                            zis, normalizedName, captureManifest);
                    totalSize += entryContent.sizeBytes();

                    if (captureManifest && entryContent.bytes() != null) {
                        manifestCandidates.put(normalizedName, entryContent.bytes());
                    }
                }

                zis.closeEntry();
            }
        } catch (PackageValidationException e) {
            throw e;
        } catch (IOException e) {
            throw new PackageValidationException(
                    "VALIDATION_ERROR", "校验过程中出错: " + e.getMessage());
        }

        String packageRootPrefix = detectSingleRootFolder(fileEntries);
        Set<String> logicalEntries = normalizeLogicalEntries(rawEntries, packageRootPrefix);

        GameManifest manifest = parseManifestFromCandidates(manifestCandidates, packageRootPrefix);
        if (manifest == null) {
            throw new PackageValidationException(
                    "MISSING_MANIFEST", "压缩包缺少 manifest.json");
        }

        try {
            manifest.validate();
        } catch (IllegalArgumentException e) {
            throw new PackageValidationException(
                    "INVALID_MANIFEST_FORMAT", e.getMessage());
        }

        if (expectedVersion != null && !manifest.version().equals(expectedVersion)) {
            throw new PackageValidationException(
                    "VERSION_MISMATCH",
                    "manifest 版本(" + manifest.version() + ")与声明版本(" + expectedVersion + ")不一致");
        }

        String normalizedEntry = normalizeManifestPath(manifest.entry(), "entry");
        if (!logicalEntries.contains(normalizedEntry)) {
            throw new PackageValidationException(
                    "MISSING_ENTRY", "入口文件不存在: " + manifest.entry());
        }

        if (manifest.isFlash() && !normalizedEntry.endsWith(".swf")) {
            throw new PackageValidationException(
                    "INVALID_ENTRY_TYPE", "Flash 包的 entry 必须是 .swf 文件: " + manifest.entry());
        }

        if (manifest.isH5() && !(normalizedEntry.endsWith(".html") || normalizedEntry.endsWith(".htm"))) {
            throw new PackageValidationException(
                    "INVALID_ENTRY_TYPE", "H5 包的 entry 必须是 HTML 文件: " + manifest.entry());
        }

        log.info(
                "包校验通过: sha256={}, entries={}, manifest={} type={}",
                sha256, logicalEntries.size(), manifest.name(), manifest.type()
        );
        return new ValidationResult(sha256, manifest, totalSize, logicalEntries);
    }

    public void quickCheck(Path file, long maxSizeBytes) {
        try {
            long size = Files.size(file);
            if (size <= 0) {
                throw new PackageValidationException("EMPTY_FILE", "文件为空");
            }
            if (size > maxSizeBytes) {
                throw new PackageValidationException(
                        "PACKAGE_TOO_LARGE",
                        "文件大小 " + (size / 1024 / 1024) + "MB 超过限制 " + (maxSizeBytes / 1024 / 1024) + "MB"
                );
            }

            byte[] header = new byte[4];
            try (InputStream in = Files.newInputStream(file)) {
                in.read(header);
            }
            if (header[0] != 0x50 || header[1] != 0x4B || header[2] != 0x03 || header[3] != 0x04) {
                throw new PackageValidationException("INVALID_FILE_FORMAT", "不是有效的 zip 文件");
            }
        } catch (IOException e) {
            throw new PackageValidationException("VALIDATION_ERROR", "快速检查失败: " + e.getMessage());
        }
    }

    private String normalizeZipEntryName(String rawPath) {
        if (rawPath.contains("..")) {
            throw new PackageValidationException(
                    "PATH_TRAVERSAL_DETECTED", "压缩包包含路径穿越: " + rawPath);
        }
        Path normalized = Path.of(rawPath).normalize();
        if (normalized.isAbsolute() || normalized.startsWith("..")) {
            throw new PackageValidationException(
                    "PATH_TRAVERSAL_DETECTED", "压缩包包含不安全路径: " + rawPath);
        }
        String normalizedPath = normalized.toString().replace('\\', '/');
        if (normalizedPath.isBlank() || ".".equals(normalizedPath)) {
            throw new PackageValidationException(
                    "PATH_TRAVERSAL_DETECTED", "压缩包包含空路径: " + rawPath);
        }
        return normalizedPath;
    }

    private Set<String> normalizeLogicalEntries(Set<String> rawEntries, String packageRootPrefix) {
        Set<String> logicalEntries = new HashSet<>();
        for (String entry : rawEntries) {
            String normalized = stripPackageRootPrefix(entry, packageRootPrefix);
            if (!normalized.isBlank()) {
                logicalEntries.add(normalized);
            }
        }
        return logicalEntries;
    }

    private String detectSingleRootFolder(List<String> fileEntries) {
        if (fileEntries.isEmpty()) {
            return null;
        }

        String prefix = null;
        for (String entry : fileEntries) {
            int slashIndex = entry.indexOf('/');
            if (slashIndex <= 0) {
                return null;
            }

            String currentPrefix = entry.substring(0, slashIndex);
            if (prefix == null) {
                prefix = currentPrefix;
            } else if (!prefix.equals(currentPrefix)) {
                return null;
            }
        }

        return prefix;
    }

    private GameManifest parseManifestFromCandidates(
            Map<String, byte[]> manifestCandidates,
            String packageRootPrefix
    ) {
        for (Map.Entry<String, byte[]> candidate : manifestCandidates.entrySet()) {
            String logicalCandidate = stripPackageRootPrefix(candidate.getKey(), packageRootPrefix);
            if ("manifest.json".equals(logicalCandidate)) {
                return parseManifest(candidate.getValue());
            }
        }
        return null;
    }

    private GameManifest parseManifest(byte[] manifestBytes) {
        try {
            JsonNode node = objectMapper.readTree(manifestBytes);
            if (!(node instanceof ObjectNode objectNode)) {
                throw new PackageValidationException(
                        "INVALID_MANIFEST_FORMAT", "manifest.json 必须是对象");
            }

            JsonNode typeNode = objectNode.get("type");
            if (typeNode == null || typeNode.asText().isBlank()) {
                String inferredType = inferLegacyType(objectNode.path("entry").asText(""));
                if (!inferredType.isBlank()) {
                    objectNode.put("type", inferredType);
                }
            }

            return objectMapper.treeToValue(objectNode, GameManifest.class);
        } catch (IOException e) {
            throw new PackageValidationException(
                    "INVALID_MANIFEST_FORMAT", "manifest.json 不是合法 JSON: " + e.getMessage());
        }
    }

    private String inferLegacyType(String entry) {
        if (entry == null) {
            return "";
        }
        String normalizedEntry = entry.trim().toLowerCase();
        if (normalizedEntry.endsWith(".swf")) {
            return "flash";
        }
        if (normalizedEntry.endsWith(".wasm") || normalizedEntry.endsWith(".data")) {
            return "unity-webgl";
        }
        if (normalizedEntry.endsWith(".html") || normalizedEntry.endsWith(".htm")) {
            return "h5";
        }
        return "";
    }

    private String normalizeManifestPath(String rawPath, String fieldName) {
        try {
            Path normalized = Path.of(rawPath).normalize();
            if (normalized.isAbsolute() || normalized.startsWith("..")) {
                throw new IllegalArgumentException(fieldName + " 路径越界: " + rawPath);
            }
            String normalizedPath = normalized.toString().replace('\\', '/');
            if (normalizedPath.isBlank() || ".".equals(normalizedPath)) {
                throw new IllegalArgumentException(fieldName + " 路径为空: " + rawPath);
            }
            return normalizedPath;
        } catch (RuntimeException e) {
            throw new PackageValidationException("INVALID_MANIFEST_FORMAT", e.getMessage());
        }
    }

    private String stripPackageRootPrefix(String entry, String packageRootPrefix) {
        if (packageRootPrefix == null || packageRootPrefix.isBlank()) {
            return entry;
        }

        if (entry.equals(packageRootPrefix)) {
            return "";
        }

        String normalizedPrefix = packageRootPrefix + "/";
        if (entry.startsWith(normalizedPrefix)) {
            return entry.substring(normalizedPrefix.length());
        }
        return entry;
    }

    private boolean isManifestCandidate(String normalizedName) {
        return "manifest.json".equals(normalizedName) || normalizedName.endsWith("/manifest.json");
    }

    private EntryReadResult readEntryContent(ZipInputStream zis, String entryName, boolean captureBytes)
            throws IOException {
        ByteArrayOutputStream output = captureBytes ? new ByteArrayOutputStream() : null;
        byte[] buffer = new byte[8192];
        long totalBytes = 0;
        int read;

        while ((read = zis.read(buffer)) != -1) {
            totalBytes += read;
            if (totalBytes > MAX_UNCOMPRESSED_ENTRY_BYTES) {
                throw new PackageValidationException(
                        "ENTRY_TOO_LARGE",
                        "单个文件超过 " + MAX_UNCOMPRESSED_ENTRY_MB + "MB: " + entryName);
            }
            if (output != null) {
                output.write(buffer, 0, read);
            }
        }

        return new EntryReadResult(totalBytes, output != null ? output.toByteArray() : null);
    }

    private record EntryReadResult(long sizeBytes, byte[] bytes) {}
}
