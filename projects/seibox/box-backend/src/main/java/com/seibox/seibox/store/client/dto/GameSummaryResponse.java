package com.seibox.seibox.store.client.dto;

/**
 * 客户端首页游戏列表响应。
 */
public record GameSummaryResponse(
        Long id,
        String name,
        String description,
        String category,
        String iconUrl,
        String latestVersion,
        long installCount
) {
}
