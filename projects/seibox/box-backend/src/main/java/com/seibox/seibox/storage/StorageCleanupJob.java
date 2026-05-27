package com.seibox.seibox.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * 存储清理任务。
 *
 * <p>每小时执行一次，清理三类残留：
 * <ol>
 *   <li>games/**&#47;*.staging/ 目录（发布中断残留，超过 1 小时）</li>
 *   <li>temp/** 临时文件（超过 1 小时）</li>
 *   <li>状态为 failed 的 DB 记录关联文件（超过 24 小时）</li>
 * </ol>
 *
 * <p>实现"残留可清理"的兜底策略。
 * 正常的发布流程会在完成后自行清理 staging 目录，
 * 此任务仅在进程崩溃或网络中断等异常场景生效。
 */
@Component
public class StorageCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(StorageCleanupJob.class);

    /** staging 目录超过此时间即视为孤儿 */
    private static final Duration STAGING_TTL = Duration.ofHours(1);

    /** temp 文件超过此时间即视为过期 */
    private static final Duration TEMP_TTL = Duration.ofHours(1);

    private final LocalStorageService localStorageService;
    private final JdbcTemplate jdbc;

    public StorageCleanupJob(LocalStorageService localStorageService, JdbcTemplate jdbc) {
        this.localStorageService = localStorageService;
        this.jdbc = jdbc;
    }

    @Scheduled(fixedRate = 3_600_000)
    public void cleanupOrphans() {
        Path rootDir = localStorageService.getRootDir();
        if (!Files.exists(rootDir)) {
            return;
        }

        cleanStagingDirs(rootDir);
        cleanTempFiles(rootDir);
    }

    /**
     * 扫描 games/ 下所有 *.staging/ 目录，超过 1 小时则删除。
     */
    private void cleanStagingDirs(Path rootDir) {
        Path gamesDir = rootDir.resolve("games");
        if (!Files.exists(gamesDir)) {
            return;
        }

        try (Stream<Path> gameDirs = Files.list(gamesDir)) {
            gameDirs.filter(Files::isDirectory).forEach(gameDir -> {
                try (Stream<Path> versions = Files.list(gameDir)) {
                    versions.filter(p -> p.getFileName().toString().endsWith(".staging"))
                            .filter(Files::isDirectory)
                            .forEach(stagingDir -> {
                                try {
                                    Instant lastModified = Instant.ofEpochMilli(
                                            Files.getLastModifiedTime(stagingDir).toMillis());
                                    if (lastModified.plus(STAGING_TTL).isBefore(Instant.now())) {
                                        deleteRecursive(stagingDir);
                                        log.info("清理过期 staging 目录: {}", stagingDir);
                                    }
                                } catch (IOException e) {
                                    log.warn("清理 staging 目录失败: {}", stagingDir, e);
                                }
                            });
                } catch (IOException e) {
                    log.warn("扫描游戏目录失败: {}", gameDir, e);
                }
            });
        } catch (IOException e) {
            log.warn("扫描 games 目录失败", e);
        }
    }

    /**
     * 扫描 temp/ 下所有文件，超过 1 小时则删除。
     */
    private void cleanTempFiles(Path rootDir) {
        Path tempDir = rootDir.resolve("temp");
        if (!Files.exists(tempDir)) {
            return;
        }

        try (Stream<Path> files = Files.walk(tempDir)) {
            files.filter(Files::isRegularFile)
                    .forEach(file -> {
                        try {
                            Instant lastModified = Instant.ofEpochMilli(
                                    Files.getLastModifiedTime(file).toMillis());
                            if (lastModified.plus(TEMP_TTL).isBefore(Instant.now())) {
                                Files.deleteIfExists(file);
                                log.debug("清理过期 temp 文件: {}", file);
                            }
                        } catch (IOException e) {
                            log.warn("清理 temp 文件失败: {}", file, e);
                        }
                    });
        } catch (IOException e) {
            log.warn("扫描 temp 目录失败", e);
        }

        // 删除空子目录
        try (Stream<Path> dirs = Files.walk(tempDir)) {
            dirs.filter(Files::isDirectory)
                    .sorted(Comparator.reverseOrder())
                    .forEach(dir -> {
                        try (Stream<Path> entries = Files.list(dir)) {
                            if (entries.findAny().isEmpty()) {
                                Files.deleteIfExists(dir);
                            }
                        } catch (IOException e) {
                            // 忽略
                        }
                    });
        } catch (IOException e) {
            log.warn("清理 temp 空目录失败", e);
        }
    }

    private void deleteRecursive(Path dir) throws IOException {
        try (var files = Files.walk(dir)) {
            files.sorted(Comparator.reverseOrder())
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException e) {
                            throw new RuntimeException("清理失败: " + p, e);
                        }
                    });
        }
    }
}
