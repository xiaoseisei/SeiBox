package com.seibox.seibox.auth;

import com.seibox.seibox.auth.dto.CurrentUserResponse;
import com.seibox.seibox.auth.dto.LoginRequest;
import com.seibox.seibox.auth.dto.LoginResponse;
import com.seibox.seibox.auth.dto.RegisterRequest;
import com.seibox.seibox.store.PackageValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final JdbcTemplate jdbc;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;

    public AuthService(JdbcTemplate jdbc,
                       JwtService jwtService,
                       RefreshTokenService refreshTokenService,
                       PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public LoginResponse register(RegisterRequest request, String deviceInfo) {
        String username = normalize(request.username());
        String password = normalize(request.password());
        String nickname = request.nickname() != null ? request.nickname().trim() : username;

        if (username.isBlank() || password.isBlank()) {
            throw new PackageValidationException("AUTH_INVALID_INPUT", "用户名和密码不能为空");
        }
        if (password.length() < 6) {
            throw new PackageValidationException("AUTH_INVALID_INPUT", "密码至少 6 位");
        }

        Long exists = jdbc.queryForObject(
                "SELECT COUNT(1) FROM mini_user WHERE username = ?", Long.class, username
        );
        if (exists != null && exists > 0) {
            throw new PackageValidationException("AUTH_USERNAME_TAKEN", "用户名已存在");
        }

        String passwordHash = passwordEncoder.encode(password);

        Long userId = jdbc.queryForObject(
                "INSERT INTO mini_user (username, password, nickname, role) VALUES (?, ?, ?, 'user') RETURNING id",
                Long.class, username, passwordHash, nickname
        );

        log.info("新用户注册: userId={}, username={}", userId, username);

        return issueTokenPair(userId, username, "user", deviceInfo);
    }

    @Transactional
    public LoginResponse login(LoginRequest request, String deviceInfo) {
        String username = normalize(request.username());
        String password = request.password() != null ? request.password() : "";

        if (username.isBlank()) {
            throw new PackageValidationException("AUTH_INVALID_INPUT", "用户名不能为空");
        }

        var users = jdbc.query(
                "SELECT id, password, nickname, role FROM mini_user WHERE username = ?",
                (rs, rowNum) -> new Object[]{
                        rs.getLong("id"),
                        rs.getString("password"),
                        rs.getString("nickname"),
                        rs.getString("role")
                },
                username
        );

        if (users.isEmpty()) {
            throw new PackageValidationException("AUTH_INVALID_CREDENTIALS", "用户名或密码错误");
        }

        Object[] user = users.get(0);
        Long userId = (Long) user[0];
        String storedHash = (String) user[1];

        if (storedHash != null && storedHash.startsWith("{noop}")) {
            String plainPassword = storedHash.substring(6);
            if (!plainPassword.equals(password)) {
                throw new PackageValidationException("AUTH_INVALID_CREDENTIALS", "用户名或密码错误");
            }
            jdbc.update("UPDATE mini_user SET password = ? WHERE id = ?",
                    passwordEncoder.encode(password), userId);
        } else {
            if (!passwordEncoder.matches(password, storedHash)) {
                throw new PackageValidationException("AUTH_INVALID_CREDENTIALS", "用户名或密码错误");
            }
        }

        String nickname = (String) user[2];
        String role = (String) user[3];

        log.info("用户登录: userId={}, username={}", userId, username);

        return issueTokenPair(userId, username, role, deviceInfo);
    }

    @Transactional
    public LoginResponse refresh(String rawRefreshToken, String deviceInfo) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new PackageValidationException("AUTH_REFRESH_MISSING", "Refresh token 缺失");
        }

        if (!jwtService.validateToken(rawRefreshToken)) {
            throw new PackageValidationException("AUTH_REFRESH_INVALID", "Refresh token 无效或已过期");
        }

        RefreshTokenService.ConsumeResult result = refreshTokenService.consumeToken(rawRefreshToken);

        if (result.equals(RefreshTokenService.ConsumeResult.REPLAY_DETECTED)) {
            log.warn("检测到 refresh token 重放攻击，已撤销该用户全部 token");
            throw new PackageValidationException("AUTH_REFRESH_REPLAY", "检测到异常登录，请重新登录");
        }

        if (!result.valid()) {
            throw new PackageValidationException("AUTH_REFRESH_INVALID", "Refresh token 无效或已过期");
        }

        Long userId = result.userId();

        var users = jdbc.query(
                "SELECT username, role FROM mini_user WHERE id = ?",
                (rs, rowNum) -> new Object[]{
                        rs.getString("username"),
                        rs.getString("role")
                },
                userId
        );

        if (users.isEmpty()) {
            throw new PackageValidationException("AUTH_USER_NOT_FOUND", "用户不存在");
        }

        String username = (String) users.get(0)[0];
        String role = (String) users.get(0)[1];

        return issueTokenPair(userId, username, role, deviceInfo);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenService.consumeToken(rawRefreshToken);
        }
    }

    public CurrentUserResponse currentUser() {
        Long userId = getCurrentUserId();
        if (userId == null) {
            throw new PackageValidationException("AUTH_NOT_AUTHENTICATED", "未登录");
        }

        var users = jdbc.query(
                "SELECT username, nickname, avatar_url, role FROM mini_user WHERE id = ?",
                (rs, rowNum) -> new CurrentUserResponse(
                        userId,
                        rs.getString("username"),
                        rs.getString("nickname"),
                        rs.getString("avatar_url"),
                        rs.getString("role")
                ),
                userId
        );

        if (users.isEmpty()) {
            throw new PackageValidationException("AUTH_USER_NOT_FOUND", "用户不存在");
        }

        return users.get(0);
    }

    private LoginResponse issueTokenPair(Long userId, String username, String role, String deviceInfo) {
        String accessToken = jwtService.issueAccessToken(userId, username, role);
        String refreshToken = jwtService.issueRefreshToken(userId);

        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);
        refreshTokenService.storeToken(refreshToken, userId, deviceInfo, expiresAt);

        return new LoginResponse(accessToken, refreshToken, userId, username, role);
    }

    public static Long getCurrentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        if (auth.getPrincipal() instanceof Long userId) return userId;
        return null;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
