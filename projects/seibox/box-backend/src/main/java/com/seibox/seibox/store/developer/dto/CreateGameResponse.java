package com.seibox.seibox.store.developer.dto;

/**
 * 新增游戏响应。
 *
 * 创建成功后前端需要立刻拿到新游戏 ID 和基础摘要，
 * 以便刷新列表并可直接跳转到发布台。
 */
public record CreateGameResponse(
        Long id,
        String name,
        String description,
        String category,
        String iconUrl,
        String status,
        String latestVersion,
        long installCount
) {
}
