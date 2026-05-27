package com.seibox.seibox.store.developer;

import com.seibox.seibox.storage.LocalStorageService;
import com.seibox.seibox.storage.StorageService;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.developer.dto.PublishResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Service
public class VersionPublishService {

    private static final Logger log = LoggerFactory.getLogger(VersionPublishService.class);

    private final DeveloperGameService developerGameService;
    private final InspectSessionManager sessionManager;
    private final StorageService storageService;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate txTemplate;

    public VersionPublishService(
            DeveloperGameService developerGameService,
            InspectSessionManager sessionManager,
            StorageService storageService,
            JdbcTemplate jdbc,
            TransactionTemplate txTemplate
    ) {
        this.developerGameService = developerGameService;
        this.sessionManager = sessionManager;
        this.storageService = storageService;
        this.jdbc = jdbc;
        this.txTemplate = txTemplate;
    }

    public PublishResponse publish(Long gameId, String version, String changelog,
                                   boolean forceUpdate, String inspectToken) {
        developerGameService.assertGameOwnedByCurrentUser(gameId);

        InspectSessionManager.InspectSession session = sessionManager.consume(inspectToken);

        String objectPath = buildObjectPath(session.sha256());
        Path stagingRoot = Path.of("games", String.valueOf(gameId), "v" + version + ".staging");
        Path targetRoot = Path.of("games", String.valueOf(gameId), "v" + version);

        Long versionId = insertProcessing(gameId, version, objectPath, changelog, forceUpdate, session);

        try {
            StorageService.StoredFile storedFile = storageService.moveToPermanent(
                    session.tempKey(), Path.of(objectPath)
            );

            Path fullDir = stagingRoot.resolve("full");
            storageService.decompress(storedFile.permanentPath(), fullDir);
            writeGameSignature(stagingRoot.resolve("game.sig"), session.sha256());
            atomicSwap(stagingRoot, targetRoot);

            completePublish(versionId, gameId, version, objectPath, session);

            log.info("游戏版本发布成功: gameId={}, version={}, sha256={}",
                    gameId, version, session.sha256());

            return buildPublishResponse(gameId, version, session, storedFile);

        } catch (Exception e) {
            String errorCode = e instanceof PackageValidationException pve
                    ? pve.getCode() : "PUBLISH_FAILED";
            recordFailure(versionId, errorCode, e.getMessage());
            cleanStagingDir(stagingRoot);

            log.error("发布流程失败: gameId={}, version={}, code={}", gameId, version, errorCode, e);
            if (e instanceof PackageValidationException pve) {
                throw pve;
            }
            throw new PackageValidationException(errorCode, "发布失败: " + e.getMessage());
        }
    }

    private Long insertProcessing(
            Long gameId, String version, String objectPath,
            String changelog, boolean forceUpdate,
            InspectSessionManager.InspectSession session
    ) {
        return txTemplate.execute(status ->
                jdbc.queryForObject(
                        """
                        INSERT INTO mini_game_version
                            (game_id, version, file_path, file_size_bytes, sha256, changelog,
                             force_update, status, manifest_name, entry_file, asset_count)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 'processing', ?, ?, ?)
                        RETURNING id
                        """,
                        Long.class,
                        gameId, version, objectPath, session.fileSizeBytes(), session.sha256(),
                        changelog == null ? "" : changelog, forceUpdate,
                        session.manifest().name(), session.manifest().entry(),
                        session.manifest().permissions().size()
                )
        );
    }

    private void completePublish(
            Long versionId, Long gameId, String version,
            String objectPath, InspectSessionManager.InspectSession session
    ) {
        txTemplate.executeWithoutResult(status -> {
            int updated = jdbc.update(
                    "UPDATE mini_game_version SET status = 'ready' WHERE id = ? AND status = 'processing'",
                    versionId
            );
            if (updated != 1) {
                throw new PackageValidationException(
                        "CONCURRENT_UPDATE",
                        "版本状态异常，预期 processing，可能已被并发修改: versionId=" + versionId
                );
            }

            jdbc.update(
                    """
                    INSERT INTO mini_file_object
                        (object_key, original_name, size_bytes, sha256, content_type, storage_path)
                    VALUES (?, ?, ?, ?, 'application/zip', ?)
                    ON CONFLICT (object_key) DO NOTHING
                    """,
                    session.sha256(), session.originalFilename(), session.fileSizeBytes(),
                    session.sha256(), objectPath
            );

            int gameUpdated = jdbc.update(
                    """
                    UPDATE mini_game
                    SET latest_version = ?, status = 'published', updated_at = now()
                    WHERE id = ?
                    """,
                    version, gameId
            );
            if (gameUpdated != 1) {
                throw new PackageValidationException(
                        "GAME_NOT_FOUND", "更新 latest_version 失败，游戏不存在: " + gameId);
            }
        });
    }

    private void recordFailure(Long versionId, String errorCode, String errorMessage) {
        try {
            txTemplate.executeWithoutResult(status -> jdbc.update(
                    """
                    UPDATE mini_game_version
                    SET status = 'failed', error_code = ?, error_message = ?,
                        failed_at = now()
                    WHERE id = ? AND status = 'processing'
                    """,
                    errorCode, errorMessage, versionId
            ));
        } catch (Exception e) {
            log.warn("记录发布失败状态时出错: versionId={}", versionId, e);
        }
    }

    private void atomicSwap(Path stagingRoot, Path targetRoot) {
        if (!(storageService instanceof LocalStorageService localStorageService)) {
            throw new IllegalStateException("当前仅支持 LocalStorageService 的目录切换");
        }
        Path absoluteStaging = localStorageService.getRootDir().resolve(stagingRoot);
        Path absoluteTarget = localStorageService.getRootDir().resolve(targetRoot);

        try {
            if (Files.exists(absoluteTarget)) {
                deleteRecursive(absoluteTarget);
            }
            Files.move(absoluteStaging, absoluteTarget, StandardCopyOption.REPLACE_EXISTING);
            log.debug("原子切换成功: {} -> {}", stagingRoot, targetRoot);
        } catch (IOException e) {
            throw new PackageValidationException(
                    "ATOMIC_SWAP_FAILED",
                    "目录切换失败: " + stagingRoot + " -> " + targetRoot + ": " + e.getMessage()
            );
        }
    }

    private void cleanStagingDir(Path stagingRoot) {
        if (!(storageService instanceof LocalStorageService localStorageService)) {
            return;
        }
        Path absoluteStaging = localStorageService.getRootDir().resolve(stagingRoot);
        if (!Files.exists(absoluteStaging)) {
            return;
        }
        try {
            deleteRecursive(absoluteStaging);
            log.info("已清理残留 staging 目录: {}", stagingRoot);
        } catch (IOException e) {
            log.warn("清理 staging 目录失败: {}", stagingRoot, e);
        }
    }

    private void deleteRecursive(Path dir) throws IOException {
        try (var files = Files.walk(dir)) {
            files.sorted(java.util.Comparator.reverseOrder())
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException e) {
                            throw new RuntimeException("清理失败: " + p, e);
                        }
                    });
        }
    }

    private void writeGameSignature(Path relativeSigPath, String sha256) {
        if (!(storageService instanceof LocalStorageService localStorageService)) {
            throw new IllegalStateException("当前仅支持 LocalStorageService 写入 game.sig");
        }
        try {
            Path absoluteSigPath = localStorageService.getRootDir().resolve(relativeSigPath);
            Files.createDirectories(absoluteSigPath.getParent());
            Files.writeString(absoluteSigPath, sha256);
        } catch (IOException e) {
            throw new PackageValidationException(
                    "SIG_WRITE_FAILED", "写入 game.sig 失败: " + e.getMessage());
        }
    }

    private String buildObjectPath(String sha256) {
        return "objects/" + sha256.substring(0, 2) + "/" + sha256;
    }

    private PublishResponse buildPublishResponse(
            Long gameId, String version,
            InspectSessionManager.InspectSession session,
            StorageService.StoredFile storedFile
    ) {
        var createdAt = jdbc.queryForObject(
                "SELECT created_at FROM mini_game_version WHERE game_id = ? AND version = ?",
                java.sql.Timestamp.class, gameId, version
        );
        return new PublishResponse(
                gameId,
                version,
                session.sha256(),
                storedFile.sizeBytes(),
                "ready",
                createdAt != null ? createdAt.toInstant() : java.time.Instant.now()
        );
    }
}
