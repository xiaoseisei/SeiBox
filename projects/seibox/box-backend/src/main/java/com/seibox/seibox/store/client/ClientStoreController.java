package com.seibox.seibox.store.client;

import com.seibox.seibox.common.ApiResponse;
import com.seibox.seibox.storage.StorageService;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.client.dto.GameResolveResponse;
import com.seibox.seibox.store.client.dto.GameSummaryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.InputStream;
import java.util.Map;

/**
 * 客户端商店接口控制器。
 */
@RestController
@RequestMapping("/api/client")
public class ClientStoreController {

    private static final Logger log = LoggerFactory.getLogger(ClientStoreController.class);

    private final GameDistributionService distributionService;
    private final StorageService storageService;

    public ClientStoreController(
            GameDistributionService distributionService,
            StorageService storageService
    ) {
        this.distributionService = distributionService;
        this.storageService = storageService;
    }

    /**
     * 客户端首页游戏列表。
     *
     * GET /api/client/games
     */
    @GetMapping(
            value = "/games",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<java.util.List<GameSummaryResponse>> listGames() {
        return ApiResponse.ok(distributionService.listPublishedGames());
    }

    /**
     * 版本解析接口。
     *
     * GET /api/client/games/{gameId}/resolve?current_version=1.0.0
     */
    @GetMapping(
            value = "/games/{gameId}/resolve",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<GameResolveResponse> resolveVersion(
            @PathVariable Long gameId,
            @RequestParam(value = "current_version", defaultValue = "") String currentVersion
    ) {
        GameResolveResponse result = distributionService.resolveVersion(gameId, currentVersion);
        return ApiResponse.ok(result);
    }

    /**
     * 下载游戏包。
     *
     * GET /api/client/games/{gameId}/versions/{version}/package
     */
    @GetMapping(
            value = "/games/{gameId}/versions/{version}/package",
            produces = MediaType.APPLICATION_OCTET_STREAM_VALUE
    )
    public ResponseEntity<InputStreamResource> downloadPackage(
            @PathVariable Long gameId,
            @PathVariable String version,
            @RequestHeader(value = "Range", required = false) String rangeHeader
    ) throws Exception {
        if (rangeHeader == null || rangeHeader.isBlank()) {
            StorageService.DownloadResource resource =
                    distributionService.getDownloadResource(gameId, version);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.setContentLength(resource.contentLength());
            headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");
            headers.set("X-Content-SHA256", resource.sha256());

            return ResponseEntity.ok()
                    .headers(headers)
                    .body(new InputStreamResource(resource.inputStream()));
        }

        StorageService.DownloadResource metadataResource =
                distributionService.getDownloadResource(gameId, version);

        long totalLength;
        String sha256;
        try {
            totalLength = metadataResource.contentLength();
            sha256 = metadataResource.sha256();
        } finally {
            metadataResource.close();
        }

        RangeRequest range = parseRangeHeader(rangeHeader, totalLength);

        InputStream stream = storageService.getDownloadStream(
                distributionService.getVersionFilePath(gameId, version),
                range.start(), range.end()
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");
        headers.set("X-Content-SHA256", sha256);
        headers.set(HttpHeaders.CONTENT_RANGE,
                "bytes " + range.start() + "-" + range.end() + "/" + totalLength);
        headers.setContentLength(range.end() - range.start() + 1);

        return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
                .headers(headers)
                .body(new InputStreamResource(stream));
    }

    private RangeRequest parseRangeHeader(String rangeHeader, long totalLength) {
        if (!rangeHeader.startsWith("bytes=")) {
            throw new PackageValidationException(
                    "RANGE_NOT_SATISFIABLE", "不支持的 Range 格式: " + rangeHeader
            );
        }

        String rangeValue = rangeHeader.substring("bytes=".length()).trim();
        String[] parts = rangeValue.split("-", 2);

        if (parts.length != 2 || parts[0].isBlank()) {
            throw new PackageValidationException(
                    "RANGE_NOT_SATISFIABLE", "非法的 Range 格式: " + rangeHeader
            );
        }

        long start;
        long end;
        try {
            start = Long.parseLong(parts[0]);
            end = parts[1].isBlank() ? totalLength - 1 : Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            throw new PackageValidationException(
                    "RANGE_NOT_SATISFIABLE", "Range 不是有效数字: " + rangeHeader
            );
        }

        if (start < 0 || start >= totalLength) {
            throw new PackageValidationException(
                    "RANGE_NOT_SATISFIABLE", "Range 起始位置越界: " + start
            );
        }
        if (end < start || end >= totalLength) {
            throw new PackageValidationException(
                    "RANGE_NOT_SATISFIABLE", "Range 结束位置越界: " + end
            );
        }

        return new RangeRequest(start, end);
    }

    private record RangeRequest(long start, long end) {
    }

    @ExceptionHandler(PackageValidationException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handlePackageValidationException(
            PackageValidationException exception
    ) {
        log.warn("下载请求失败: errorCode={}, message={}", exception.getCode(), exception.getMessage());

        ApiResponse<Map<String, String>> response = new ApiResponse<>(
                400, exception.getMessage(), Map.of("errorCode", exception.getCode())
        );
        return ResponseEntity.badRequest().body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleUnexpectedException(
            Exception exception
    ) {
        log.error("下载接口发生未预期异常", exception);

        ApiResponse<Map<String, String>> response = new ApiResponse<>(
                500, "服务器内部错误", Map.of("errorCode", "INTERNAL_SERVER_ERROR")
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
