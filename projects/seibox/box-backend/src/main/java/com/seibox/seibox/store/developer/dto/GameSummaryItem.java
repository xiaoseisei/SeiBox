package com.seibox.seibox.store.developer.dto;

/**
 * 游戏列表项，面向上游开发者门户。
 *
 * 由 GET /api/developer/games 返回。
 */
public record GameSummaryItem(
        Long id,
        String name,
        String description,
        String category,
        String status,
        String latestVersion,
        String iconUrl,
        long installCount,
        String reviewStatus,
        String reviewComment,
        java.time.Instant reviewedAt,
        String reviewedBy
) {
}
