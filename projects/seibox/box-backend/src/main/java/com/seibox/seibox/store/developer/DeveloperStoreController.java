package com.seibox.seibox.store.developer;

import com.seibox.seibox.common.ApiResponse;
import com.seibox.seibox.common.CurrentUser;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.developer.dto.CreateGameRequest;
import com.seibox.seibox.store.developer.dto.CreateGameResponse;
import com.seibox.seibox.store.developer.dto.GameSummaryItem;
import com.seibox.seibox.store.developer.dto.GameVersionItem;
import com.seibox.seibox.store.developer.dto.InspectResponse;
import com.seibox.seibox.store.developer.dto.PublishRequest;
import com.seibox.seibox.store.developer.dto.PublishResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

/**
 * 开发者商店接口控制器。
 */
@RestController
@RequestMapping("/api/developer")
public class DeveloperStoreController {

    private static final Logger log = LoggerFactory.getLogger(DeveloperStoreController.class);

    private final DeveloperGameService developerGameService;
    private final PackageInspectService inspectPackageService;
    private final VersionPublishService publishService;
    private final DeveloperVersionDeleteService versionDeleteService;
    private final JdbcTemplate jdbc;

    public DeveloperStoreController(
            DeveloperGameService developerGameService,
            PackageInspectService inspectPackageService,
            VersionPublishService publishService,
            DeveloperVersionDeleteService versionDeleteService,
            JdbcTemplate jdbc
    ) {
        this.developerGameService = developerGameService;
        this.inspectPackageService = inspectPackageService;
        this.publishService = publishService;
        this.versionDeleteService = versionDeleteService;
        this.jdbc = jdbc;
    }

    private static final RowMapper<GameSummaryItem> GAME_SUMMARY_ROW_MAPPER = (ResultSet rs, int rowNum) ->
            new GameSummaryItem(
                    rs.getLong("id"),
                    rs.getString("name"),
                    rs.getString("description"),
                    rs.getString("category"),
                    rs.getString("status"),
                    rs.getString("latest_version"),
                    rs.getString("icon_url"),
                    rs.getLong("install_count"),
                    rs.getString("review_status"),
                    rs.getString("review_comment"),
                    rs.getTimestamp("reviewed_at") != null ? rs.getTimestamp("reviewed_at").toInstant() : null,
                    rs.getString("reviewed_by")
            );

    // ========== query ==========

    @PostMapping(
            value = "/games",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<CreateGameResponse> createGame(@RequestBody CreateGameRequest request) {
        log.info("收到新建游戏请求: name={}, category={}", request.name(), request.category());
        return ApiResponse.ok(developerGameService.createGame(request));
    }

    @GetMapping(
            value = "/games",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<List<GameSummaryItem>> listGames(
            @RequestParam(value = "status", defaultValue = "active") String status
    ) {
        String normalizedStatus = status == null ? "active" : status.trim().toLowerCase();
        String sql;
        Object[] args;

        if ("archived".equals(normalizedStatus)) {
            sql = """
                    SELECT id, name, description, category, status, latest_version, icon_url, install_count,
                           review_status, review_comment, reviewed_at, reviewed_by
                    FROM mini_game WHERE developer_id = ? AND status = 'archived' ORDER BY updated_at DESC
                    """;
            args = new Object[]{CurrentUser.requireUserId()};
        } else if ("all".equals(normalizedStatus)) {
            sql = """
                    SELECT id, name, description, category, status, latest_version, icon_url, install_count,
                           review_status, review_comment, reviewed_at, reviewed_by
                    FROM mini_game WHERE developer_id = ? ORDER BY updated_at DESC
                    """;
            args = new Object[]{CurrentUser.requireUserId()};
        } else {
            sql = """
                    SELECT id, name, description, category, status, latest_version, icon_url, install_count,
                           review_status, review_comment, reviewed_at, reviewed_by
                    FROM mini_game WHERE developer_id = ? AND status <> 'archived' ORDER BY updated_at DESC
                    """;
            args = new Object[]{CurrentUser.requireUserId()};
        }

        return ApiResponse.ok(jdbc.query(sql, GAME_SUMMARY_ROW_MAPPER, args));
    }

    @PatchMapping(
            value = "/games/{gameId}/archive",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> archiveGame(@PathVariable Long gameId) {
        log.info("收到归档游戏请求: gameId={}", gameId);
        developerGameService.archiveGame(gameId);
        return ApiResponse.ok(null);
    }

    @PatchMapping(
            value = "/games/{gameId}/restore",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> restoreGame(@PathVariable Long gameId) {
        log.info("收到恢复游戏请求: gameId={}", gameId);
        developerGameService.restoreGame(gameId);
        return ApiResponse.ok(null);
    }

    @PostMapping(
            value = "/games/{gameId}/submit",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> submitForReview(@PathVariable Long gameId) {
        log.info("收到提交审核请求: gameId={}", gameId);
        developerGameService.submitForReview(gameId);
        return ApiResponse.ok(null);
    }

    @GetMapping(
            value = "/games/{gameId}/versions",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<List<GameVersionItem>> listVersions(@PathVariable Long gameId) {
        return ApiResponse.ok(developerGameService.listVersions(gameId));
    }

    // ========== inspect ==========

    @PostMapping(
            value = "/packages/inspect",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<InspectResponse> inspectPackage(@RequestParam("file") MultipartFile file) {
        log.info("收到预检识别请求: fileName={}, size={}", file.getOriginalFilename(), file.getSize());
        InspectResponse result = inspectPackageService.inspect(file);
        return ApiResponse.ok(result);
    }

    // ========== publish ==========

    @PostMapping(
            value = "/games/{gameId}/versions/publish",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<PublishResponse> publishVersion(
            @PathVariable Long gameId,
            @RequestBody PublishRequest request
    ) {
        log.info("收到发布请求: gameId={}, version={}, token={}", gameId, request.version(), request.inspectToken());
        PublishResponse result = publishService.publish(
                gameId,
                request.version(),
                request.changelog(),
                request.forceUpdate(),
                request.inspectToken()
        );
        return ApiResponse.ok(result);
    }

    // ========== review ==========

    @GetMapping(
            value = "/admin/games/pending",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<List<GameSummaryItem>> listPendingGames() {
        return ApiResponse.ok(developerGameService.listPendingGames());
    }

    @PostMapping(
            value = "/admin/games/{gameId}/approve",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> approveGame(
            @PathVariable Long gameId,
            @RequestParam(value = "reviewer", defaultValue = "admin") String reviewer
    ) {
        developerGameService.approveGame(gameId, reviewer);
        return ApiResponse.ok(null);
    }

    @PostMapping(
            value = "/admin/games/{gameId}/reject",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> rejectGame(
            @PathVariable Long gameId,
            @RequestParam(value = "reviewer", defaultValue = "admin") String reviewer,
            @RequestBody Map<String, String> body
    ) {
        developerGameService.rejectGame(gameId, body.getOrDefault("comment", ""), reviewer);
        return ApiResponse.ok(null);
    }

    // ========== delete ==========

    @DeleteMapping(
            value = "/games/{gameId}/versions/{version}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<Void> deleteVersion(
            @PathVariable Long gameId,
            @PathVariable String version
    ) {
        log.info("收到删除版本请求: gameId={}, version={}", gameId, version);
        versionDeleteService.deleteVersion(gameId, version);
        return ApiResponse.ok(null);
    }

    @ExceptionHandler(PackageValidationException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handlePackageValidationException(
            PackageValidationException exception
    ) {
        log.warn("上传请求失败: errorCode={}, message={}", exception.getCode(), exception.getMessage());
        ApiResponse<Map<String, String>> response = new ApiResponse<>(
                400,
                exception.getMessage(),
                Map.of("errorCode", exception.getCode())
        );
        return ResponseEntity.badRequest().body(response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleUnexpectedException(Exception exception) {
        log.error("上传接口发生未预期异常", exception);
        ApiResponse<Map<String, String>> response = new ApiResponse<>(
                500,
                "服务器内部错误",
                Map.of("errorCode", "INTERNAL_SERVER_ERROR")
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
