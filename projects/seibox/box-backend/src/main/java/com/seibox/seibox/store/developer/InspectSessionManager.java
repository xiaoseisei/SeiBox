package com.seibox.seibox.store.developer;

import com.seibox.seibox.storage.LocalStorageService;
import com.seibox.seibox.store.GamePackageValidator;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.dto.GameManifest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * inspectToken 会话管理器。
 *
 * <p>当开发者上传 zip 包进行预检时，{@link PackageInspectService} 会先做识别，
 * 然后在此创建一条临时会话。后续 publish 接口通过 consume() 消费此会话，
 * 完成正式发布。consume() 用 remove 而非 get——发布成功即销毁会话，防止重复发布。
 *
 * <p>会话 30 分钟 TTL。{@link #evictExpired()} 每 5 分钟清理过期条目并删除对应的 temp 文件。
 */
@Component
public class InspectSessionManager {

    private static final Logger log = LoggerFactory.getLogger(InspectSessionManager.class);
    private static final Duration SESSION_TTL = Duration.ofMinutes(30);

    private final ConcurrentHashMap<String, InspectSession> sessions = new ConcurrentHashMap<>();
    private final LocalStorageService localStorageService;

    public InspectSessionManager(LocalStorageService localStorageService) {
        this.localStorageService = localStorageService;
    }

    /**
     * 预检会话。
     *
     * @param tempKey           StorageService 返回的相对 key（如 "temp/inspect/xxx.zip"）
     * @param sha256            文件 SHA-256
     * @param manifest          解析出的 manifest
     * @param zipEntries        zip 内所有 entry 名
     * @param fileSizeBytes     文件大小
     * @param originalFilename  原始文件名
     * @param createdAt         创建时间
     */
    public record InspectSession(
            String tempKey,
            String sha256,
            GameManifest manifest,
            Set<String> zipEntries,
            long fileSizeBytes,
            String originalFilename,
            Instant createdAt
    ) {
        boolean isExpired() {
            return Instant.now().isAfter(createdAt.plus(SESSION_TTL));
        }
    }

    /**
     * 创建预检会话。
     *
     * @param tempKey          StorageService 返回的相对 key
     * @param validation       校验结果（含 sha256 / manifest / zipEntries）
     * @param fileSizeBytes    文件大小
     * @param originalFilename 原始文件名
     * @return inspectToken
     */
    public String createSession(
            String tempKey,
            GamePackageValidator.ValidationResult validation,
            long fileSizeBytes,
            String originalFilename
    ) {
        String token = "is_" + UUID.randomUUID().toString().replace("-", "");
        sessions.put(token, new InspectSession(
                tempKey,
                validation.sha256(),
                validation.manifest(),
                validation.zipEntries(),
                fileSizeBytes,
                originalFilename,
                Instant.now()
        ));
        log.info("创建预检会话: token={}, fileName={}, sha256={}",
                token, originalFilename, validation.sha256());
        return token;
    }

    /**
     * 消费（取出并删除）预检会话。
     * 用 remove 而非 get，防止重复发布。
     */
    public InspectSession consume(String token) {
        InspectSession session = sessions.remove(token);
        if (session == null) {
            throw new PackageValidationException(
                    "INSPECT_EXPIRED",
                    "inspectToken 无效或已过期，请重新上传"
            );
        }
        if (session.isExpired()) {
            cleanupSessionFiles(session);
            throw new PackageValidationException(
                    "INSPECT_EXPIRED",
                    "inspectToken 已过期（超过 30 分钟），请重新上传"
            );
        }
        return session;
    }

    /**
     * 每 5 分钟清理过期会话。
     */
    @Scheduled(fixedRate = 300_000)
    public void evictExpired() {
        if (sessions.isEmpty()) {
            return;
        }

        int before = sessions.size();
        sessions.values().removeIf(session -> {
            if (session.isExpired()) {
                cleanupSessionFiles(session);
                return true;
            }
            return false;
        });
        int after = sessions.size();
        int removed = before - after;
        if (removed > 0) {
            log.info("清理过期预检会话: removed={}, remaining={}", removed, after);
        }
    }

    /**
     * 获取当前会话数（用于测试/监控）。
     */
    int activeSessionCount() {
        return sessions.size();
    }

    private Path resolveTempPath(InspectSession session) {
        return localStorageService.getRootDir().resolve(Path.of(session.tempKey()));
    }

    private void cleanupSessionFiles(InspectSession session) {
        try {
            Path tempPath = resolveTempPath(session);
            if (Files.exists(tempPath)) {
                Files.deleteIfExists(tempPath);
                log.debug("清理预检临时文件: {}", tempPath);
            }
        } catch (IOException e) {
            log.warn("清理预检临时文件失败: tempKey={}", session.tempKey(), e);
        }
    }
}
