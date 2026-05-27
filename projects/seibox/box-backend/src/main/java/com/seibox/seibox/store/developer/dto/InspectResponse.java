package com.seibox.seibox.store.developer.dto;

import com.seibox.seibox.store.dto.GameManifest;

/**
 * 预检识别响应，由 POST /api/developer/packages/inspect 返回。
 *
 * @param inspectToken  预检令牌，后续用于正式发布
 * @param fileName      原始文件名
 * @param sizeBytes     文件大小
 * @param sha256        文件哈希
 * @param manifest      解析出的 manifest
 * @param validation    校验结果明细
 */
public record InspectResponse(
        String inspectToken,
        String fileName,
        long sizeBytes,
        String sha256,
        GameManifest manifest,
        ValidationDetails validation
) {
    public record ValidationDetails(
            boolean manifestFound,
            boolean entryFound,
            boolean shellFound,
            boolean assetsResolved,
            int checksPassed,
            int checksTotal
    ) {}
}
