package com.seibox.seibox.store.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.nio.file.Path;
import java.util.List;

/**
 * SeiBox 游戏包 manifest.json 的后端映射。
 *
 * <p>契约字段：
 * <ul>
 *   <li>name</li>
 *   <li>version</li>
 *   <li>type: h5 / flash / unity-webgl</li>
 *   <li>entry: 相对入口路径</li>
 *   <li>permissions: network / storage / websocket</li>
 *   <li>containerMinVersion</li>
 * </ul>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GameManifest(
        @JsonProperty(required = true)
        String name,

        @JsonProperty(required = true)
        String version,

        @JsonProperty(required = true)
        String type,

        @JsonProperty(required = true)
        String entry,

        List<String> assets,

        List<String> permissions,

        String containerMinVersion
) {
    public GameManifest {
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
        containerMinVersion = normalizeOptional(containerMinVersion, "0.1.0");
        type = normalizeOptional(type, inferLegacyType(entry));
    }

    public boolean isH5() {
        return "h5".equals(type);
    }

    public boolean isFlash() {
        return "flash".equals(type);
    }

    public boolean isUnityWebgl() {
        return "unity-webgl".equals(type);
    }

    /**
     * 只校验 manifest 字段自身是否合法。
     */
    public void validate() {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name 不能为空");
        }
        if (version == null || !version.matches("\\d+\\.\\d+\\.\\d+(?:[-+][0-9A-Za-z.-]+)?")) {
            throw new IllegalArgumentException("version 格式错误，需语义化版本: " + version);
        }
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("type 不能为空");
        }
        if (!isSupportedType(type)) {
            throw new IllegalArgumentException("type 不支持: " + type);
        }
        if (entry == null || entry.isBlank()) {
            throw new IllegalArgumentException("entry 不能为空");
        }
        validateManifestPath("entry", entry);

        if (permissions == null) {
            throw new IllegalArgumentException("permissions 不能为空");
        }
        for (int i = 0; i < permissions.size(); i++) {
            String permission = normalizePermission(permissions.get(i));
            if (permission.isBlank()) {
                throw new IllegalArgumentException("permissions[" + i + "] 不能为空");
            }
            if (!isSupportedPermission(permission)) {
                throw new IllegalArgumentException("未知权限声明: " + permission);
            }
        }

        if (containerMinVersion == null || !containerMinVersion.matches("\\d+\\.\\d+\\.\\d+(?:[-+][0-9A-Za-z.-]+)?")) {
            throw new IllegalArgumentException("containerMinVersion 格式错误: " + containerMinVersion);
        }
    }

    private static boolean isSupportedType(String value) {
        return "h5".equals(value) || "flash".equals(value) || "unity-webgl".equals(value);
    }

    private static boolean isSupportedPermission(String value) {
        return "network".equals(value) || "storage".equals(value) || "websocket".equals(value);
    }

    private static String normalizePermission(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }

    private void validateManifestPath(String fieldName, String rawPath) {
        String normalized = normalizeRelativePath(rawPath);
        if (!rawPath.equals(normalized)) {
            throw new IllegalArgumentException(fieldName + " 必须使用规范化相对路径: " + rawPath);
        }
    }

    private String normalizeRelativePath(String rawPath) {
        Path normalized = Path.of(rawPath).normalize();
        if (normalized.isAbsolute() || normalized.startsWith("..")) {
            throw new IllegalArgumentException("路径不能越界: " + rawPath);
        }
        String normalizedPath = normalized.toString().replace('\\', '/');
        if (normalizedPath.isBlank() || ".".equals(normalizedPath)) {
            throw new IllegalArgumentException("路径不能为空: " + rawPath);
        }
        return normalizedPath;
    }

    private static String normalizeOptional(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static String inferLegacyType(String entry) {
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
}
