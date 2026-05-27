package com.seibox.seibox.store.developer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 正式发布请求体，由 POST /api/developer/games/{gameId}/versions/publish 接收。
 *
 * @param inspectToken 预检令牌
 * @param version      发布版本号
 * @param changelog    更新日志
 * @param forceUpdate  是否强制更新
 */
public record PublishRequest(
        @JsonProperty(required = true)
        String inspectToken,

        @JsonProperty(required = true)
        String version,

        String changelog,

        @JsonProperty(defaultValue = "false")
        boolean forceUpdate
) {
}
