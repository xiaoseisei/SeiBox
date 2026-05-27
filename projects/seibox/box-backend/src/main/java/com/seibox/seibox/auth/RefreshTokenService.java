package com.seibox.seibox.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;

@Service
public class RefreshTokenService {

    private final JdbcTemplate jdbc;

    public RefreshTokenService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void storeToken(String rawToken, Long userId, String deviceInfo, Instant expiresAt) {
        String hash = sha256(rawToken);
        jdbc.update(
                "INSERT INTO mini_refresh_token (token_hash, user_id, device_info, expires_at) VALUES (?, ?, ?, ?)",
                hash, userId, deviceInfo, Timestamp.from(expiresAt)
        );
    }

    @Transactional
    public ConsumeResult consumeToken(String rawToken) {
        String hash = sha256(rawToken);

        var rows = jdbc.query(
                "SELECT id, user_id, revoked_at, expires_at FROM mini_refresh_token WHERE token_hash = ?",
                (rs, rowNum) -> new Object[]{
                        rs.getLong("id"),
                        rs.getLong("user_id"),
                        rs.getTimestamp("revoked_at"),
                        rs.getTimestamp("expires_at").toInstant()
                },
                hash
        );

        if (rows.isEmpty()) {
            return ConsumeResult.INVALID;
        }

        Object[] row = rows.get(0);
        Long userId = (Long) row[1];
        Instant expiresAt = (Instant) row[3];

        if (Instant.now().isAfter(expiresAt)) {
            return ConsumeResult.INVALID;
        }

        if (row[2] != null) {
            revokeAllForUser(userId);
            return ConsumeResult.REPLAY_DETECTED;
        }

        jdbc.update("UPDATE mini_refresh_token SET revoked_at = now() WHERE token_hash = ?", hash);

        return new ConsumeResult(true, userId);
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        jdbc.update(
                "UPDATE mini_refresh_token SET revoked_at = now() WHERE user_id = ? AND revoked_at IS NULL",
                userId
        );
    }

    @Transactional
    public int cleanExpired() {
        return jdbc.update("DELETE FROM mini_refresh_token WHERE expires_at < now()");
    }

    public record ConsumeResult(boolean valid, Long userId) {
        public static final ConsumeResult INVALID = new ConsumeResult(false, null);
        public static final ConsumeResult REPLAY_DETECTED = new ConsumeResult(false, null);
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 不可用", e);
        }
    }
}
