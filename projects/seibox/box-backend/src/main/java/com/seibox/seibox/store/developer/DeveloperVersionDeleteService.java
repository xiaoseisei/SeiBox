package com.seibox.seibox.store.developer;

import com.seibox.seibox.store.PackageValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.util.List;

@Service
public class DeveloperVersionDeleteService {

    private static final Logger log = LoggerFactory.getLogger(DeveloperVersionDeleteService.class);

    private final DeveloperGameService developerGameService;
    private final JdbcTemplate jdbc;

    public DeveloperVersionDeleteService(DeveloperGameService developerGameService, JdbcTemplate jdbc) {
        this.developerGameService = developerGameService;
        this.jdbc = jdbc;
    }

    @Transactional
    public void deleteVersion(Long gameId, String version) {
        developerGameService.assertGameOwnedByCurrentUser(gameId);
        assertVersionExists(gameId, version);

        boolean wasLatest = isLatestVersion(gameId, version);

        int deleted = jdbc.update(
                "DELETE FROM mini_game_version WHERE game_id = ? AND version = ?",
                gameId, version
        );

        if (deleted != 1) {
            throw new PackageValidationException(
                    "DELETE_FAILED", "删除版本记录失败: gameId=" + gameId + ", version=" + version);
        }

        if (wasLatest) {
            rollbackLatestVersion(gameId);
        }

        log.info("版本已删除: gameId={}, version={}, wasLatest={}", gameId, version, wasLatest);
    }

    private void assertVersionExists(Long gameId, String version) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(1) FROM mini_game_version WHERE game_id = ? AND version = ?",
                Long.class, gameId, version);
        if (count == null || count == 0L) {
            throw new PackageValidationException(
                    "VERSION_NOT_FOUND", "版本不存在: gameId=" + gameId + ", version=" + version);
        }
    }

    private boolean isLatestVersion(Long gameId, String version) {
        String latest = jdbc.queryForObject(
                "SELECT latest_version FROM mini_game WHERE id = ?",
                String.class, gameId);
        return version.equals(latest);
    }

    private void rollbackLatestVersion(Long gameId) {
        List<String> remaining = jdbc.query(
                "SELECT version FROM mini_game_version WHERE game_id = ? ORDER BY created_at DESC LIMIT 1",
                (ResultSet rs, int rowNum) -> rs.getString("version"),
                gameId);

        if (!remaining.isEmpty()) {
            String previousVersion = remaining.get(0);
            jdbc.update(
                    "UPDATE mini_game SET latest_version = ?, updated_at = now() WHERE id = ?",
                    previousVersion, gameId);
            log.info("latest_version 已回退: gameId={}, newLatest={}", gameId, previousVersion);
        } else {
            jdbc.update(
                    "UPDATE mini_game SET latest_version = NULL, updated_at = now() WHERE id = ?",
                    gameId);
            log.info("latest_version 已置空: gameId={}", gameId);
        }
    }
}
