package com.seibox.minibox.save;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SaveSnapshotRepository {

    private final JdbcTemplate jdbcTemplate;

    public SaveSnapshotRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 查询指定游戏的最新 saveVersion，无记录时返回 null */
    public Integer maxSaveVersion(Long userId, Long gameId) {
        return jdbcTemplate.queryForObject(
            "select max(save_version) from mini_save_snapshot where user_id = ? and game_id = ?",
            Integer.class, userId, gameId);
    }

    /** 查询指定游戏的最新存档负载 */
    public String findPayloadByGameId(Long userId, Long gameId) {
        var list = jdbcTemplate.query(
            "select payload_json from mini_save_snapshot where user_id = ? and game_id = ? order by save_version desc limit 1",
            (rs, rn) -> rs.getString("payload_json"),
            userId, gameId);
        return list.isEmpty() ? null : list.getFirst();
    }

    /** 写入存档快照，默认使用 demo 用户 (user_id=1) */
    public void save(Long userId, Long gameId, int saveVersion, String deviceId, String payload, String conflictResult) {
        jdbcTemplate.update("""
            insert into mini_save_snapshot
                (game_id, user_id, device_id, save_version, payload_json, conflict_result)
            values (?, ?, ?, ?, ?, ?)
            """,
            gameId, userId, deviceId, saveVersion, payload, conflictResult);
    }
}
