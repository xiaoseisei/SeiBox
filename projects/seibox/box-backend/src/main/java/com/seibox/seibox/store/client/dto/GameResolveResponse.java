package com.seibox.seibox.store.client.dto;

/**
 * 客户端请求"我当前版本该怎么更新"时的响应结构。
 */
public record GameResolveResponse(
        String latestVersion,
        boolean needUpdate,
        String updateType,
        DeltaInfo delta,
        FullInfo full
) {

    public record DeltaInfo(
            String baseVersion,
            String downloadUrl,
            long patchSizeBytes,
            String patchSha256
    ) {
    }

    public record FullInfo(
            String downloadUrl,
            long packageSizeBytes,
            String packageSha256
    ) {
    }
}
