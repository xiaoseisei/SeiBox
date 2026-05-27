package com.seibox.seibox.store.developer.dto;

/**
 * 新增游戏请求。
 *
 * 当前阶段先收集最小必要字段：
 * - name
 * - description
 * - category
 * - iconUrl
 *
 * 开发者认证尚未接入，因此 developerId 由服务端当前策略决定。
 */
public record CreateGameRequest(
        String name,
        String description,
        String category,
        String iconUrl
) {
}
