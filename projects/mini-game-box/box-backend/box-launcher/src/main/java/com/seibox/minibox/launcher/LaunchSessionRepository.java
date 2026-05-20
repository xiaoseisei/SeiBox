package com.seibox.minibox.launcher;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LaunchSessionRepository {

    private final JdbcTemplate jdbcTemplate;

    public LaunchSessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(Long userId, LaunchPrepareResponse response) {
        jdbcTemplate.update("""
            insert into mini_launch_session
                (session_id, user_id, game_id, launch_url, shell_url, manifest_url,
                 entry_mode, startup_mode, cache_policy, main_package_version,
                 main_package_hash, resource_json, preload_assets_json)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb)
            """,
            response.sessionId(),
            userId,
            response.gameId(),
            response.launchUrl(),
            response.shellUrl(),
            response.manifestUrl(),
            response.entryMode(),
            response.startupMode(),
            response.cachePolicy(),
            response.mainPackageVersion(),
            response.mainPackageHash(),
            toJson(response.resource()),
            toJson(response.preloadAssets())
        );
    }

    private static String toJson(Object obj) {
        // Jackson ObjectMapper 在 runtime 可用, 用 toString 兜底
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
