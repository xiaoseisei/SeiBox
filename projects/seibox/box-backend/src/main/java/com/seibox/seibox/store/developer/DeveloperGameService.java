package com.seibox.seibox.store.developer;

import com.seibox.seibox.auth.JwtAuthenticationFilter;
import com.seibox.seibox.common.CurrentUser;
import com.seibox.seibox.store.PackageValidationException;
import com.seibox.seibox.store.developer.dto.CreateGameRequest;
import com.seibox.seibox.store.developer.dto.CreateGameResponse;
import com.seibox.seibox.store.developer.dto.GameSummaryItem;
import com.seibox.seibox.store.developer.dto.GameVersionItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Service
public class DeveloperGameService {

    private static final RowMapper<GameVersionItem> GAME_VERSION_ROW_MAPPER = (ResultSet rs, int rowNum) ->
            new GameVersionItem(
                    rs.getLong("id"),
                    rs.getLong("game_id"),
                    rs.getString("version"),
                    rs.getLong("file_size_bytes"),
                    rs.getString("sha256"),
                    rs.getString("changelog"),
                    rs.getBoolean("force_update"),
                    rs.getString("status"),
                    rs.getString("manifest_name"),
                    rs.getString("entry_file"),
                    rs.getInt("asset_count"),
                    toInstant(rs.getTimestamp("created_at")),
                    rs.getString("error_code"),
                    rs.getString("error_message"),
                    toInstant(rs.getTimestamp("failed_at"))
            );

    private final JdbcTemplate jdbc;

    public DeveloperGameService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public CreateGameResponse createGame(CreateGameRequest request) {
        final String name = normalizeRequired(request.name(), "娓告垙鍚嶇О涓嶈兘涓虹┖");
        final String description = normalizeOptional(request.description());
        final String category = normalizeOptional(request.category()).isBlank()
                ? "casual"
                : normalizeOptional(request.category());
        final String iconUrl = normalizeOptional(request.iconUrl());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    """
                    INSERT INTO mini_game
                        (name, description, developer_id, category, icon_url, status,
                         review_status, review_comment, reviewed_at, reviewed_by,
                         install_count, latest_version, created_at, updated_at)
                    VALUES
                        (?, ?, ?, ?, ?, 'draft', 'pending_review', '', NULL, '', 0, NULL, now(), now())
                    """,
                    new String[]{"id"}
            );
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setLong(3, currentDeveloperId());
            ps.setString(4, category);
            ps.setString(5, iconUrl);
            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();
        if (key == null) {
            throw new PackageValidationException("GAME_CREATE_FAILED", "鍒涘缓娓告垙澶辫触锛氭湭杩斿洖涓婚敭");
        }

        return new CreateGameResponse(
                key.longValue(),
                name,
                description,
                category,
                iconUrl,
                "draft",
                null,
                0L
        );
    }

    public void assertGameOwnedByCurrentUser(Long gameId) {
        if (gameId == null || gameId <= 0) {
            throw new PackageValidationException("INVALID_GAME_ID", "gameId 闈炴硶");
        }

        Long exists = jdbc.queryForObject(
                "SELECT COUNT(1) FROM mini_game WHERE id = ?",
                Long.class,
                gameId
        );
        if (exists == null || exists == 0L) {
            throw new PackageValidationException("GAME_NOT_FOUND", "娓告垙涓嶅瓨鍦? " + gameId);
        }

        Long owned = jdbc.queryForObject(
                "SELECT COUNT(1) FROM mini_game WHERE id = ? AND developer_id = ?",
                Long.class,
                gameId,
                currentDeveloperId()
        );
        if (owned == null || owned == 0L) {
            throw new PackageValidationException("GAME_FORBIDDEN", "娓告垙涓嶅睘浜庡綋鍓嶅紑鍙戣€? " + gameId);
        }
    }

    public List<GameVersionItem> listVersions(Long gameId) {
        assertGameOwnedByCurrentUser(gameId);

        return jdbc.query(
                """
                SELECT id, game_id, version, file_size_bytes, sha256, changelog,
                       force_update, status, manifest_name, entry_file, asset_count,
                       created_at, error_code, error_message, failed_at
                FROM mini_game_version
                WHERE game_id = ?
                ORDER BY created_at DESC
                """,
                GAME_VERSION_ROW_MAPPER,
                gameId
        );
    }

    public List<GameSummaryItem> listPendingGames() {
        assertAdminUser();

        return jdbc.query(
                """
                SELECT id, name, description, category, status, latest_version, icon_url, install_count,
                       review_status, review_comment, reviewed_at, reviewed_by
                FROM mini_game
                WHERE review_status = 'pending_review'
                ORDER BY updated_at DESC
                """,
                (ResultSet rs, int rowNum) -> new GameSummaryItem(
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
                        toInstant(rs.getTimestamp("reviewed_at")),
                        rs.getString("reviewed_by")
                )
        );
    }

    @Transactional
    public void archiveGame(Long gameId) {
        assertGameOwnedByCurrentUser(gameId);

        int updated = jdbc.update(
                """
                UPDATE mini_game
                SET status = 'archived', updated_at = now()
                WHERE id = ? AND developer_id = ? AND status <> 'archived'
                """,
                gameId,
                currentDeveloperId()
        );

        if (updated == 0) {
            throw new PackageValidationException("GAME_ALREADY_ARCHIVED", "娓告垙宸插綊妗ｏ紝鏃犻渶閲嶅鎿嶄綔");
        }
    }

    @Transactional
    public void restoreGame(Long gameId) {
        assertGameOwnedByCurrentUser(gameId);

        int updated = jdbc.update(
                """
                UPDATE mini_game
                SET status = 'draft', updated_at = now()
                WHERE id = ? AND developer_id = ? AND status = 'archived'
                """,
                gameId,
                currentDeveloperId()
        );

        if (updated == 0) {
            throw new PackageValidationException("GAME_NOT_ARCHIVED", "娓告垙褰撳墠涓嶆槸褰掓。鐘舵€侊紝鏃犳硶鎭㈠");
        }
    }

    @Transactional
    public void submitForReview(Long gameId) {
        assertGameOwnedByCurrentUser(gameId);
        ensureNotArchived(gameId);

        int updated = jdbc.update(
                """
                UPDATE mini_game
                SET review_status = 'pending_review',
                    review_comment = '',
                    reviewed_at = NULL,
                    reviewed_by = '',
                    updated_at = now()
                WHERE id = ? AND developer_id = ?
                """,
                gameId,
                currentDeveloperId()
        );

        if (updated == 0) {
            throw new PackageValidationException("GAME_NOT_FOUND", "娓告垙涓嶅瓨鍦? " + gameId);
        }
    }

    @Transactional
    public void approveGame(Long gameId, String reviewerName) {
        assertAdminUser();

        int updated = jdbc.update(
                """
                UPDATE mini_game
                SET review_status = 'approved',
                    review_comment = '',
                    reviewed_at = now(),
                    reviewed_by = ?,
                    status = 'published',
                    updated_at = now()
                WHERE id = ?
                """,
                normalizeReviewer(reviewerName),
                gameId
        );

        if (updated == 0) {
            throw new PackageValidationException("GAME_NOT_FOUND", "娓告垙涓嶅瓨鍦? " + gameId);
        }
    }

    @Transactional
    public void rejectGame(Long gameId, String comment, String reviewerName) {
        assertAdminUser();

        int updated = jdbc.update(
                """
                UPDATE mini_game
                SET review_status = 'rejected',
                    review_comment = ?,
                    reviewed_at = now(),
                    reviewed_by = ?,
                    status = 'draft',
                    updated_at = now()
                WHERE id = ?
                """,
                normalizeOptional(comment),
                normalizeReviewer(reviewerName),
                gameId
        );

        if (updated == 0) {
            throw new PackageValidationException("GAME_NOT_FOUND", "娓告垙涓嶅瓨鍦? " + gameId);
        }
    }

    private String normalizeRequired(String value, String errorMessage) {
        if (value == null || value.isBlank()) {
            throw new PackageValidationException("INVALID_GAME_REQUEST", errorMessage);
        }
        return value.trim();
    }

    private String normalizeOptional(String value) {
        return value == null ? "" : value.trim();
    }

    private String normalizeReviewer(String reviewerName) {
        String reviewer = normalizeOptional(reviewerName);
        return reviewer.isEmpty() ? "admin" : reviewer;
    }

    private void ensureNotArchived(Long gameId) {
        String status = jdbc.queryForObject(
                "SELECT status FROM mini_game WHERE id = ?",
                String.class,
                gameId
        );
        if ("archived".equalsIgnoreCase(status)) {
            throw new PackageValidationException("GAME_ALREADY_ARCHIVED", "娓告垙宸插綊妗? " + gameId);
        }
    }

    private void assertAdminUser() {
        JwtAuthenticationFilter.TokenUser user = CurrentUser.getUserOrNull();
        if (user == null || user.role() == null || !"admin".equalsIgnoreCase(user.role())) {
            throw new PackageValidationException("FORBIDDEN", "仅管理员可以执行审核操作");
        }
    }

    private long currentDeveloperId() {
        return CurrentUser.requireUserId();
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
