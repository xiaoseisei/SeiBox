package com.seibox.seibox.store.developer.dto;

import java.time.Instant;

/**
 * 正式发布响应，由 POST /api/developer/games/{gameId}/versions/publish 返回。
 */
public record PublishResponse(
        Long gameId,
        String version,
        String sha256,
        long sizeBytes,
        String status,
        Instant createdAt
) {
}
