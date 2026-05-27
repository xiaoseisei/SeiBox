package com.seibox.seibox.store.developer.dto;

import java.time.Instant;

/**
 * 版本列表项，含 manifest 摘要字段和错误信息。
 *
 * 由 GET /api/developer/games/{gameId}/versions 返回。
 */
public record GameVersionItem(
        Long id,
        Long gameId,
        String version,
        long fileSizeBytes,
        String sha256,
        String changelog,
        boolean forceUpdate,
        String status,
        String manifestName,
        String entry,
        int assetCount,
        Instant createdAt,
        String errorCode,
        String errorMessage,
        Instant failedAt
) {
}
