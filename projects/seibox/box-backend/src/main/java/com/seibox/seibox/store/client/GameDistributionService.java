package com.seibox.seibox.store.client;

import com.seibox.seibox.storage.StorageService;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.client.dto.GameResolveResponse;
import com.seibox.seibox.store.client.dto.GameSummaryResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class GameDistributionService {

    private final JdbcTemplate jdbc;
    private final StorageService storageService;

    public GameDistributionService(JdbcTemplate jdbc, StorageService storageService) {
        this.jdbc = jdbc;
        this.storageService = storageService;
    }

    public List<GameSummaryResponse> listPublishedGames() {
        var rows = jdbc.queryForList(
                """
                SELECT g.id, g.name, g.description, g.category, g.icon_url, g.latest_version, g.install_count
                FROM mini_game g
                JOIN mini_game_version v
                  ON v.game_id = g.id
                 AND v.version = g.latest_version
                 AND v.status = 'ready'
                WHERE g.status = 'published'
                  AND g.latest_version IS NOT NULL
                ORDER BY g.updated_at DESC
                """
        );

        List<GameSummaryResponse> result = new ArrayList<>(rows.size());
        for (var row : rows) {
            result.add(new GameSummaryResponse(
                    ((Number) row.get("id")).longValue(),
                    (String) row.get("name"),
                    (String) row.get("description"),
                    (String) row.get("category"),
                    (String) row.get("icon_url"),
                    (String) row.get("latest_version"),
                    ((Number) row.get("install_count")).longValue()
            ));
        }
        return result;
    }

    public GameResolveResponse resolveVersion(Long gameId, String currentVersion) {
        if (gameId == null || gameId <= 0) {
            throw new PackageValidationException("INVALID_GAME_ID", "gameId 非法");
        }

        String normalizedCurrentVersion = currentVersion == null ? "" : currentVersion.trim();
        PublishedGameVersion latestVersion = fetchLatestPublishedVersion(gameId);

        boolean needUpdate = !latestVersion.version().equals(normalizedCurrentVersion);
        if (!needUpdate) {
            return new GameResolveResponse(latestVersion.version(), false, null, null, null);
        }

        String downloadUrl = "/api/client/games/" + gameId + "/versions/" + latestVersion.version() + "/package";
        return new GameResolveResponse(
                latestVersion.version(),
                true,
                "full",
                null,
                new GameResolveResponse.FullInfo(downloadUrl, latestVersion.fileSizeBytes(), latestVersion.sha256())
        );
    }

    public StorageService.DownloadResource getDownloadResource(Long gameId, String version) {
        if (gameId == null || gameId <= 0) {
            throw new PackageValidationException("INVALID_GAME_ID", "gameId 非法");
        }
        if (version == null || version.isBlank()) {
            throw new PackageValidationException("INVALID_VERSION", "version 不能为空");
        }

        PublishedGameVersion publishedVersion = fetchPublishedVersion(gameId, version);
        if (publishedVersion.filePath() == null || publishedVersion.filePath().isBlank()) {
            throw new PackageValidationException(
                    "FILE_PATH_MISSING",
                    "版本文件路径缺失: gameId=" + gameId + ", version=" + version
            );
        }

        return storageService.getDownloadResource(Path.of(publishedVersion.filePath()));
    }

    public Path getVersionFilePath(Long gameId, String version) {
        if (gameId == null || gameId <= 0) {
            throw new PackageValidationException("INVALID_GAME_ID", "gameId 非法");
        }
        if (version == null || version.isBlank()) {
            throw new PackageValidationException("INVALID_VERSION", "version 不能为空");
        }

        PublishedGameVersion publishedVersion = fetchPublishedVersion(gameId, version);
        if (publishedVersion.filePath() == null || publishedVersion.filePath().isBlank()) {
            throw new PackageValidationException(
                    "FILE_PATH_MISSING",
                    "版本文件路径缺失: gameId=" + gameId + ", version=" + version
            );
        }

        return Path.of(publishedVersion.filePath());
    }

    private PublishedGameVersion fetchLatestPublishedVersion(Long gameId) {
        var rows = jdbc.queryForList(
                """
                SELECT g.latest_version AS version, v.file_size_bytes, v.sha256, v.file_path
                FROM mini_game g
                JOIN mini_game_version v
                  ON v.game_id = g.id
                 AND v.version = g.latest_version
                 AND v.status = 'ready'
                WHERE g.id = ?
                  AND g.status = 'published'
                  AND g.latest_version IS NOT NULL
                """,
                gameId
        );

        if (rows.isEmpty()) {
            throw new PackageValidationException(
                    "GAME_NOT_FOUND",
                    "游戏不存在、未发布或当前版本不可用: " + gameId
            );
        }

        return mapPublishedVersion(rows.get(0));
    }

    private PublishedGameVersion fetchPublishedVersion(Long gameId, String version) {
        var rows = jdbc.queryForList(
                """
                SELECT v.version, v.file_size_bytes, v.sha256, v.file_path
                FROM mini_game g
                JOIN mini_game_version v
                  ON v.game_id = g.id
                 AND v.version = ?
                 AND v.status = 'ready'
                WHERE g.id = ?
                  AND g.status = 'published'
                  AND g.latest_version = v.version
                """,
                version, gameId
        );

        if (rows.isEmpty()) {
            throw new PackageValidationException(
                    "VERSION_NOT_FOUND",
                    "版本不存在或游戏未发布: gameId=" + gameId + ", version=" + version
            );
        }

        return mapPublishedVersion(rows.get(0));
    }

    private PublishedGameVersion mapPublishedVersion(Map<String, Object> row) {
        String latestVersion = (String) row.get("version");
        long fileSize = ((Number) row.get("file_size_bytes")).longValue();
        String sha256 = (String) row.get("sha256");
        String filePath = (String) row.get("file_path");
        return new PublishedGameVersion(latestVersion, fileSize, sha256, filePath);
    }

    private record PublishedGameVersion(
            String version,
            long fileSizeBytes,
            String sha256,
            String filePath
    ) {
    }
}
