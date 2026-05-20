package com.seibox.minibox.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class UserProfileRepository {

    private final JdbcTemplate jdbcTemplate;

    private static final RowMapper<UserProfile> ROW_MAPPER = (rs, rowNum) -> new UserProfile(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("password_hash"),
        rs.getString("nickname"),
        rs.getString("avatar_url"),
        rs.getString("bio"),
        rs.getInt("wallet_balance_fen"),
        rs.getString("status")
    );

    public UserProfileRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UserProfile findByUsername(String username) {
        var list = jdbcTemplate.query(
            "select id, username, password_hash, nickname, avatar_url, bio, wallet_balance_fen, status from mini_user where username = ?",
            ROW_MAPPER, username);
        return list.isEmpty() ? null : list.getFirst();
    }

    public UserProfile findById(Long userId) {
        var list = jdbcTemplate.query(
            "select id, username, password_hash, nickname, avatar_url, bio, wallet_balance_fen, status from mini_user where id = ?",
            ROW_MAPPER, userId);
        return list.isEmpty() ? null : list.getFirst();
    }

    public record UserProfile(
        Long id,
        String username,
        String passwordHash,
        String nickname,
        String avatarUrl,
        String bio,
        int walletBalanceFen,
        String status
    ) {}
}
