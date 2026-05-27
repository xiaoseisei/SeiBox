# SeiBox JWT 鉴权体系 — 工程实施计划

> **状态：** 待实施
> **设计 Spec：** 基于 2026-05-23 会议确认的四项架构决策
> **依赖：** 开发者门户已初步实现（box-backend + dev-portal）

---

## 零、已确认的架构决策

| 决策 | 结论 |
|------|------|
| 鉴权框架 | Spring Security + `OncePerRequestFilter`（非 HandlerInterceptor） |
| Token 存储(Web) | Access Token → JS 内存变量；Refresh Token → HttpOnly Secure Cookie |
| Token 存储(Flutter) | 双 Token → `flutter_secure_storage`（Keychain/Keystore） |
| Refresh 通道 | `/api/auth/refresh` 同时支持 Cookie 和 Request Body |
| 密码编码 | BCrypt（`spring-boot-starter-security` 内置 `PasswordEncoder`） |
| 身份模型 | 一个 `mini_user` 账号，开发者身份通过 `mini_developer_profile` 叠加 |
| 注册入口 | Flutter 客户端注册；Web 开发者门户仅登录 |
| Token 轮换 | Refresh Token 一次性轮换，每次刷新旧 token 失效 |
| 部署方式 | Web SPA 由 Spring Boot 直接服务（同源），Cookie 无需跨域 |

---

## 一、整体架构

### 1.1 认证流程

```
┌─────────────────────────────────────────────────────────────────────┐
│  注册（仅 Flutter 客户端）                                           │
│                                                                      │
│  POST /api/auth/register                                             │
│  { username, password }                                              │
│       │                                                              │
│       ▼                                                              │
│  AuthService.register()                                              │
│    → BCrypt 哈希密码                                                  │
│    → INSERT mini_user (role='user')                                  │
│    → 签发 Access Token (15min) + Refresh Token (7d)                  │
│    → 返回 { accessToken, refreshToken, userId, nickname }             │
└─────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────┐
│  登录（Web 开发者门户 + Flutter 客户端共用）                          │
│                                                                      │
│  POST /api/auth/login                                                │
│  { username, password }                                              │
│       │                                                              │
│       ▼                                                              │
│  AuthService.login()                                                 │
│    → 查用户 → BCrypt 校验 → 签发双 Token                              │
│    → 写入 mini_refresh_token（token_hash）                            │
│    → Response Body: { accessToken, refreshToken, userId, nickname }  │
│    → Set-Cookie: refresh_token=<token>; HttpOnly; Path=/api/auth     │
│                                                                      │
│  Web SPA：accessToken 存内存，refreshToken 由浏览器自动管理 Cookie     │
│  Flutter：两个 Token 均从 Response Body 取，存 secure storage         │
└─────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────┐
│  Token 刷新                                                          │
│                                                                      │
│  POST /api/auth/refresh                                              │
│  Cookie: refresh_token=<old>  (Web 自动携带)                          │
│  或 Body: { refreshToken: "<old>" }  (Flutter 手动发送)              │
│       │                                                              │
│       ▼                                                              │
│  AuthService.refresh()                                               │
│    → 查找 refresh token → 校验未过期未撤销                            │
│    → 撤销旧 token → 签发新 token pair → 写入新 token_hash             │
│    → Set-Cookie 更新 refresh_token                                   │
│    → 返回 { accessToken, refreshToken, ... }                         │
└─────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────┐
│  受保护请求                                                          │
│                                                                      │
│  Authorization: Bearer <accessToken>                                 │
│       │                                                              │
│       ▼                                                              │
│  JwtAuthenticationFilter (OncePerRequestFilter)                     │
│    → 提取 token → 验证签名/过期 → 解析 userId                         │
│    → 构造 UsernamePasswordAuthenticationToken                        │
│    → 注入 SecurityContextHolder                                      │
│    → 401 时前端拦截器自动调 /refresh 换新 accessToken 后重放          │
└─────────────────────────────────────────────────────────────────────┘
```

### 1.2 新增/修改文件清单

```
box-backend/
├── pom.xml                                          ← 修改: 加 spring-boot-starter-security
├── src/main/resources/
│   ├── application.yml                               ← 修改: 加 refresh-token 配置
│   └── db/migration/
│       └── V3__add_auth_tables.sql                   ← 新建: 认证相关表
│
└── src/main/java/com/seibox/seibox/
    ├── auth/                                         ← 新建包
    │   ├── AuthController.java
    │   ├── AuthService.java
    │   ├── JwtService.java
    │   ├── RefreshTokenService.java
    │   ├── JwtAuthenticationFilter.java
    │   └── dto/
    │       ├── LoginRequest.java
    │       ├── RegisterRequest.java
    │       ├── LoginResponse.java
    │       ├── RefreshRequest.java
    │       └── CurrentUserResponse.java
    ├── common/
    │   ├── SecurityConfig.java                       ← 新建: Spring Security 配置
    │   └── CurrentUser.java                          ← 新建: SecurityContext 工具
    └── store/
        └── developer/
            └── DeveloperGameService.java              ← 修改: 替换硬编码 developerId

dev-portal/
├── src/
│   ├── app.tsx                                       ← 新建: Umi 运行时配置
│   ├── access.ts                                     ← 新建: Umi 权限定义
│   ├── services/
│   │   ├── api.ts                                    ← 修改: 加 Authorization 头 + 401 处理
│   │   └── auth.ts                                   ← 新建: 认证 API
│   ├── hooks/
│   │   └── useAuth.ts                                ← 新建: 认证状态 hook
│   ├── pages/
│   │   └── Login/
│   │       └── index.tsx                             ← 新建: 登录页
│   └── layouts/
│       └── index.tsx                                 ← 修改: 加认证门控
```

### 1.3 API 端点汇总

| 方法 | 路径 | 认证 | 用途 |
|------|------|------|------|
| `POST` | `/api/auth/register` | 公开 | 用户注册 |
| `POST` | `/api/auth/login` | 公开 | 用户登录 |
| `POST` | `/api/auth/refresh` | 公开 | Token 刷新 |
| `GET` | `/api/auth/me` | 需要 | 获取当前用户信息 |
| `POST` | `/api/auth/logout` | 需要 | 登出（撤销 refresh token） |
| `GET` | `/api/client/**` | 公开 | 客户端下载/版本解析 |
| `/api/developer/**` | 全部方法 | 需要 | 开发者门户全部接口 |

---

## 二、Phase 1: 后端认证基础设施

### Task 1: 数据库迁移 V3 + Spring Security 依赖

**Files:**
- Modify: `pom.xml`
- Create: `src/main/resources/db/migration/V3__add_auth_tables.sql`
- Modify: `src/main/resources/application.yml`

- [ ] **Step 1: 添加 spring-boot-starter-security 依赖**

在 `pom.xml` 的 `<dependencies>` 中，`spring-boot-starter-web` 之后添加：

```xml
<!-- Spring Security -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

- [ ] **Step 2: 创建数据库迁移文件**

创建 `src/main/resources/db/migration/V3__add_auth_tables.sql`：

```sql
-- V3__add_auth_tables.sql
-- JWT 鉴权体系：用户角色、Refresh Token 存储、开发者档案

-- ============================================
-- 1. 用户角色扩展
-- ============================================
ALTER TABLE mini_user
    ADD COLUMN IF NOT EXISTS role TEXT NOT NULL DEFAULT 'user';

COMMENT ON COLUMN mini_user.role IS '用户角色: user / developer / admin';

-- ============================================
-- 2. Refresh Token 存储（支持轮换与撤销检测）
-- ============================================
CREATE TABLE IF NOT EXISTS mini_refresh_token (
    id               BIGSERIAL PRIMARY KEY,
    token_hash       TEXT NOT NULL UNIQUE,       -- SHA-256(refreshToken)
    user_id          BIGINT NOT NULL REFERENCES mini_user(id),
    device_info      TEXT NOT NULL DEFAULT '',   -- 设备标识（Web / Flutter-Android / Flutter-iOS）
    issued_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ NOT NULL,
    revoked_at       TIMESTAMPTZ,                -- NULL = 有效
    replaced_by_hash TEXT                         -- 轮换链追踪
);

CREATE INDEX idx_refresh_token_user ON mini_refresh_token(user_id);
CREATE INDEX idx_refresh_token_hash ON mini_refresh_token(token_hash);

-- ============================================
-- 3. 开发者档案（叠加在用户账号之上）
-- ============================================
CREATE TABLE IF NOT EXISTS mini_developer_profile (
    user_id           BIGINT PRIMARY KEY REFERENCES mini_user(id),
    organization_name TEXT NOT NULL DEFAULT '',
    contact_email     TEXT NOT NULL DEFAULT '',
    status            TEXT NOT NULL DEFAULT 'approved',  -- pending / approved / rejected
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

- [ ] **Step 3: 补充 application.yml 配置**

在 `application.yml` 的 `jwt` 段添加 `refresh-expiration` 的具体 Duration 格式：

```yaml
jwt:
  secret: seibox-local-dev-secret-min-32-chars
  access-expiration: 15m
  refresh-expiration: 7d
  issuer: seibox
```

- [ ] **Step 4: 验证迁移**

```bash
cd E:\claude\project\SeiBox\projects\seibox\box-backend
mvn clean compile
```

预期：BUILD SUCCESS，Flyway 在下次启动时自动执行 V3。

---

### Task 2: 创建 JwtService

**Files:**
- Create: `src/main/java/com/seibox/seibox/auth/JwtService.java`

- [ ] **Step 1: 创建 JwtService**

```java
package com.seibox.seibox.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 令牌签发与验证服务。
 *
 * 两套令牌：
 * - Access Token：短期 15min，承载用户身份
 * - Refresh Token：长期 7d，仅用于换新 access token
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;
    private final String issuer;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-expiration}") String accessExpiration,
            @Value("${jwt.refresh-expiration}") String refreshExpiration,
            @Value("${jwt.issuer:seibox}") String issuer
    ) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMs = parseDuration(accessExpiration);
        this.refreshExpirationMs = parseDuration(refreshExpiration);
        this.issuer = issuer;
    }

    /**
     * 签发 Access Token。
     * 客户端在后续请求的 Authorization 头中携带。
     */
    public String issueAccessToken(Long userId, String username, String role) {
        return buildToken(userId, username, role, "access", accessExpirationMs);
    }

    /**
     * 签发 Refresh Token。
     * 仅用于调用 /api/auth/refresh 获取新的 access token。
     */
    public String issueRefreshToken(Long userId) {
        return buildToken(userId, null, null, "refresh", refreshExpirationMs);
    }

    private String buildToken(Long userId, String username, String role,
                              String tokenType, long expirationMs) {
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("type", tokenType)
                .issuer(issuer)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(key);

        if (username != null) {
            builder.claim("username", username);
        }
        if (role != null) {
            builder.claim("role", role);
        }

        return builder.compact();
    }

    /**
     * 验证令牌签名与过期时间。
     */
    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 从令牌中提取用户 ID。
     */
    public Long getUserId(String token) {
        return Long.parseLong(parseClaims(token).getSubject());
    }

    /**
     * 从令牌中提取用户名。
     */
    public String getUsername(String token) {
        return parseClaims(token).get("username", String.class);
    }

    /**
     * 从令牌中提取角色。
     */
    public String getRole(String token) {
        return parseClaims(token).get("role", String.class);
    }

    /**
     * 判断令牌是否为 access 类型。
     */
    public boolean isAccessToken(String token) {
        return "access".equals(parseClaims(token).get("type", String.class));
    }

    /**
     * 获取令牌过期时间戳。
     */
    public Date getExpiration(String token) {
        return parseClaims(token).getExpiration();
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 解析 Duration 字符串（支持 "15m"、"7d"、"24h" 格式）。
     */
    private long parseDuration(String duration) {
        String trimmed = duration.trim().toLowerCase();
        if (trimmed.endsWith("ms")) {
            return Long.parseLong(trimmed.substring(0, trimmed.length() - 2));
        }
        char unit = trimmed.charAt(trimmed.length() - 1);
        long value = Long.parseLong(trimmed.substring(0, trimmed.length() - 1));
        return switch (unit) {
            case 's' -> value * 1000;
            case 'm' -> value * 60 * 1000;
            case 'h' -> value * 60 * 60 * 1000;
            case 'd' -> value * 24 * 60 * 60 * 1000;
            default -> throw new IllegalArgumentException("无法解析 duration: " + duration);
        };
    }
}
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

---

### Task 3: 创建 JwtAuthenticationFilter

**Files:**
- Create: `src/main/java/com/seibox/seibox/auth/JwtAuthenticationFilter.java`

- [ ] **Step 1: 创建过滤器**

```java
package com.seibox.seibox.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证过滤器。
 *
 * 从 Authorization 头提取 Bearer token，验证后将用户信息注入 Spring Security 上下文。
 * 仅处理 access token——refresh token 由 AuthController 单独处理。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        try {
            if (!jwtService.validateToken(token)) {
                filterChain.doFilter(request, response);
                return;
            }

            if (!jwtService.isAccessToken(token)) {
                // refresh token 不应通过 Bearer 发送
                filterChain.doFilter(request, response);
                return;
            }

            Long userId = jwtService.getUserId(token);
            String username = jwtService.getUsername(token);
            String role = jwtService.getRole(token);

            List<SimpleGrantedAuthority> authorities = List.of(
                    new SimpleGrantedAuthority("ROLE_" + role.toUpperCase())
            );

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userId, null, authorities);
            authentication.setDetails(new TokenUser(userId, username, role));

            SecurityContextHolder.getContext().setAuthentication(authentication);

        } catch (Exception e) {
            log.debug("JWT 认证失败: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    /**
     * 携带在 SecurityContext 中的用户信息。
     */
    public record TokenUser(Long userId, String username, String role) {
    }
}
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

---

### Task 4: 创建 SecurityConfig

**Files:**
- Create: `src/main/java/com/seibox/seibox/common/SecurityConfig.java`

- [ ] **Step 1: 创建 Spring Security 配置类**

```java
package com.seibox.seibox.common;

import com.seibox.seibox.auth.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Spring Security 全局配置。
 *
 * 策略：无状态 JWT，禁用 CSRF 和 Session。
 * /api/auth/** 公开，/api/developer/** 需要认证，/api/client/** 公开。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // 认证相关端点 —— 公开
                .requestMatchers("/api/auth/login").permitAll()
                .requestMatchers("/api/auth/register").permitAll()
                .requestMatchers("/api/auth/refresh").permitAll()
                // 客户端下载/解析 —— 公开
                .requestMatchers("/api/client/**").permitAll()
                // 开发者门户全部接口 —— 需要认证
                .requestMatchers("/api/developer/**").authenticated()
                // Actuator —— 公开（开发阶段）
                .requestMatchers("/actuator/**").permitAll()
                // SPA 静态资源 —— 公开
                .requestMatchers("/developer/**").permitAll()
                // 其余放行（后续可收紧）
                .anyRequest().permitAll()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    /**
     * CORS 配置：允许 dev-portal 开发服务器跨域访问。
     * 生产环境（同源部署）不需要，但开发阶段必须配置。
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("*"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

预期：项目成功编译。注意 Spring Security 默认会为所有端点生成密码，控制台日志会显示 `Using generated security password`——没关係，我们随后会用自定义配置覆盖。

---

### Task 5: 创建 RefreshTokenService

**Files:**
- Create: `src/main/java/com/seibox/seibox/auth/RefreshTokenService.java`

- [ ] **Step 1: 创建 Refresh Token 持久化服务**

```java
package com.seibox.seibox.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;

/**
 * Refresh Token 持久化服务。
 *
 * 存储的是 SHA-256(token) 哈希，而非原始 token。
 * 原始 token 仅通过响应体或 Set-Cookie 传给客户端，服务端不存明文。
 */
@Service
public class RefreshTokenService {

    private final JdbcTemplate jdbc;

    public RefreshTokenService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 存储新的 Refresh Token。
     *
     * @param rawToken    原始 token（仅用于计算哈希）
     * @param userId      所属用户
     * @param deviceInfo  设备标识
     * @param expiresAt   过期时间
     */
    @Transactional
    public void storeToken(String rawToken, Long userId, String deviceInfo, Instant expiresAt) {
        String hash = sha256(rawToken);
        jdbc.update(
                """
                INSERT INTO mini_refresh_token
                    (token_hash, user_id, device_info, expires_at)
                VALUES
                    (?, ?, ?, ?)
                """,
                hash, userId, deviceInfo, expiresAt
        );
    }

    /**
     * 消费 Refresh Token（验证 + 撤销 + 返回用户 ID）。
     *
     * 一次性语义：验证通过后立即撤销当前 token，防止重复使用。
     * 如果检测到已撤销的 token 被再次使用，视为 token 泄露，
     * 撤销该用户所有 refresh token。
     *
     * @return userId 若验证通过，null 若无效
     */
    @Transactional
    public ConsumeResult consumeToken(String rawToken) {
        String hash = sha256(rawToken);

        // 1. 查 token 记录
        var rows = jdbc.query(
                """
                SELECT id, user_id, revoked_at, expires_at
                FROM mini_refresh_token
                WHERE token_hash = ?
                """,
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

        // 2. 检查是否已过期
        if (Instant.now().isAfter(expiresAt)) {
            return ConsumeResult.INVALID;
        }

        // 3. 检查是否已被撤销 → 重放攻击，撤销全家桶
        if (row[2] != null) {
            revokeAllForUser(userId);
            return ConsumeResult.REPLAY_DETECTED;
        }

        // 4. 撤销当前 token
        jdbc.update(
                "UPDATE mini_refresh_token SET revoked_at = now() WHERE token_hash = ?",
                hash
        );

        return new ConsumeResult(true, userId);
    }

    /**
     * 撤销指定用户的所有 refresh token。
     */
    @Transactional
    public void revokeAllForUser(Long userId) {
        jdbc.update(
                "UPDATE mini_refresh_token SET revoked_at = now() WHERE user_id = ? AND revoked_at IS NULL",
                userId
        );
    }

    /**
     * 清理过期 token（定时任务调用）。
     */
    @Transactional
    public int cleanExpired() {
        return jdbc.update(
                "DELETE FROM mini_refresh_token WHERE expires_at < now()"
        );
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
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

---

### Task 6: 创建 DTO 类

**Files:**
- Create: `src/main/java/com/seibox/seibox/auth/dto/LoginRequest.java`
- Create: `src/main/java/com/seibox/seibox/auth/dto/RegisterRequest.java`
- Create: `src/main/java/com/seibox/seibox/auth/dto/LoginResponse.java`
- Create: `src/main/java/com/seibox/seibox/auth/dto/RefreshRequest.java`
- Create: `src/main/java/com/seibox/seibox/auth/dto/CurrentUserResponse.java`

- [ ] **Step 1: 创建全部 5 个 DTO record**

创建目录 `src/main/java/com/seibox/seibox/auth/dto/`，然后创建以下文件：

**LoginRequest.java**
```java
package com.seibox.seibox.auth.dto;

public record LoginRequest(String username, String password) {
}
```

**RegisterRequest.java**
```java
package com.seibox.seibox.auth.dto;

public record RegisterRequest(String username, String password, String nickname) {
}
```

**LoginResponse.java**
```java
package com.seibox.seibox.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        Long userId,
        String nickname,
        String role
) {
}
```

**RefreshRequest.java**
```java
package com.seibox.seibox.auth.dto;

/**
 * 刷新请求。
 * refreshToken 可选——Web 端通过 Cookie 发送，Flutter 通过 Body 发送。
 */
public record RefreshRequest(String refreshToken) {
}
```

**CurrentUserResponse.java**
```java
package com.seibox.seibox.auth.dto;

public record CurrentUserResponse(
        Long userId,
        String username,
        String nickname,
        String avatarUrl,
        String role
) {
}
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

---

### Task 7: 创建 AuthService

**Files:**
- Create: `src/main/java/com/seibox/seibox/auth/AuthService.java`

- [ ] **Step 1: 创建认证服务**

```java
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

/**
 * 认证服务。
 *
 * 职责：注册、登录、Token 刷新、获取当前用户。
 * 密码使用 BCrypt 哈希存储。
 */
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

    /**
     * 用户注册。
     * 仅 Flutter 客户端调用，Web 开发者门户不做开放注册。
     *
     * @param deviceInfo 设备标识，用于 refresh token 管理
     */
    @Transactional
    public LoginResponse register(RegisterRequest request, String deviceInfo) {
        String username = normalize(request.username());
        String password = normalize(request.password());
        String nickname = request.nickname() != null
                ? request.nickname().trim()
                : username;

        if (username.isBlank() || password.isBlank()) {
            throw new PackageValidationException("AUTH_INVALID_INPUT", "用户名和密码不能为空");
        }
        if (password.length() < 6) {
            throw new PackageValidationException("AUTH_INVALID_INPUT", "密码至少 6 位");
        }

        // 检查用户名唯一性
        Long exists = jdbc.queryForObject(
                "SELECT COUNT(1) FROM mini_user WHERE username = ?",
                Long.class, username
        );
        if (exists != null && exists > 0) {
            throw new PackageValidationException("AUTH_USERNAME_TAKEN", "用户名已存在");
        }

        String passwordHash = passwordEncoder.encode(password);

        Long userId = jdbc.queryForObject(
                """
                INSERT INTO mini_user (username, password, nickname, role)
                VALUES (?, ?, ?, 'user')
                RETURNING id
                """,
                Long.class, username, passwordHash, nickname
        );

        log.info("新用户注册: userId={}, username={}", userId, username);

        return issueTokenPair(userId, username, "user", deviceInfo);
    }

    /**
     * 用户登录。
     * 开发者门户和客户端共用此端点。
     *
     * @param deviceInfo Web → "web"，Flutter → "flutter-android" / "flutter-ios"
     */
    @Transactional
    public LoginResponse login(LoginRequest request, String deviceInfo) {
        String username = normalize(request.username());
        String password = request.password() != null ? request.password() : "";

        if (username.isBlank()) {
            throw new PackageValidationException("AUTH_INVALID_INPUT", "用户名不能为空");
        }

        // 查用户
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

        // 兼容旧密码格式 {noop} 前缀
        String plainPassword;
        if (storedHash != null && storedHash.startsWith("{noop}")) {
            plainPassword = storedHash.substring(6);
            if (!plainPassword.equals(password)) {
                throw new PackageValidationException("AUTH_INVALID_CREDENTIALS", "用户名或密码错误");
            }
            // 自动升级为 BCrypt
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

    /**
     * 刷新 Token。
     *
     * @param rawRefreshToken 客户端发来的 refresh token（来自 Cookie 或 Request Body）
     * @param deviceInfo      设备标识
     */
    @Transactional
    public LoginResponse refresh(String rawRefreshToken, String deviceInfo) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new PackageValidationException("AUTH_REFRESH_MISSING", "Refresh token 缺失");
        }

        // 验证 token 签名
        if (!jwtService.validateToken(rawRefreshToken)) {
            throw new PackageValidationException("AUTH_REFRESH_INVALID", "Refresh token 无效或已过期");
        }

        // 消费 refresh token（一次性）
        RefreshTokenService.ConsumeResult result = refreshTokenService.consumeToken(rawRefreshToken);

        if (result.equals(RefreshTokenService.ConsumeResult.REPLAY_DETECTED)) {
            log.warn("检测到 refresh token 重放攻击，已撤销该用户全部 token");
            throw new PackageValidationException("AUTH_REFRESH_REPLAY", "检测到异常登录，请重新登录");
        }

        if (!result.valid()) {
            throw new PackageValidationException("AUTH_REFRESH_INVALID", "Refresh token 无效或已过期");
        }

        Long userId = result.userId();

        // 查用户最新信息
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

    /**
     * 登出：撤销当前 refresh token。
     */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenService.consumeToken(rawRefreshToken);
        }
    }

    /**
     * 获取当前登录用户信息。
     */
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

    // ========== 私有方法 ==========

    /**
     * 签发 access + refresh token pair，并持久化 refresh token。
     */
    private LoginResponse issueTokenPair(Long userId, String username, String role, String deviceInfo) {
        String accessToken = jwtService.issueAccessToken(userId, username, role);
        String refreshToken = jwtService.issueRefreshToken(userId);

        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);
        refreshTokenService.storeToken(refreshToken, userId, deviceInfo, expiresAt);

        return new LoginResponse(accessToken, refreshToken, userId, username, role);
    }

    /**
     * 从 SecurityContext 获取当前用户 ID。
     */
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
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

---

### Task 8: 创建 AuthController

**Files:**
- Create: `src/main/java/com/seibox/seibox/auth/AuthController.java`

- [ ] **Step 1: 创建认证控制器**

```java
package com.seibox.seibox.auth;

import com.seibox.seibox.auth.dto.CurrentUserResponse;
import com.seibox.seibox.auth.dto.LoginRequest;
import com.seibox.seibox.auth.dto.LoginResponse;
import com.seibox.seibox.auth.dto.RefreshRequest;
import com.seibox.seibox.auth.dto.RegisterRequest;
import com.seibox.seibox.common.ApiResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/**
 * 认证控制器。
 *
 * 路径前缀：/api/auth
 *
 * 双通道 Refresh Token 设计：
 * - Web SPA：refresh token 通过 HttpOnly Cookie 自动携带
 * - Flutter 客户端：refresh token 通过 Request Body 明文传递
 * 控制器检测两种来源，优先取 Cookie。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private static final String REFRESH_COOKIE_NAME = "refresh_token";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 用户注册（仅 Flutter 客户端调用）。
     *
     * POST /api/auth/register
     */
    @PostMapping(
            value = "/register",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<LoginResponse> register(
            @RequestBody RegisterRequest request,
            @RequestHeader(value = "X-Device-Info", defaultValue = "unknown") String deviceInfo,
            HttpServletResponse response
    ) {
        log.info("注册请求: username={}, device={}", request.username(), deviceInfo);
        LoginResponse result = authService.register(request, deviceInfo);
        setRefreshCookie(response, result.refreshToken());
        return ApiResponse.ok(result);
    }

    /**
     * 用户登录。
     *
     * POST /api/auth/login
     */
    @PostMapping(
            value = "/login",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<LoginResponse> login(
            @RequestBody LoginRequest request,
            @RequestHeader(value = "X-Device-Info", defaultValue = "web") String deviceInfo,
            HttpServletResponse response
    ) {
        log.info("登录请求: username={}, device={}", request.username(), deviceInfo);
        LoginResponse result = authService.login(request, deviceInfo);
        setRefreshCookie(response, result.refreshToken());
        return ApiResponse.ok(result);
    }

    /**
     * 刷新 Token。
     *
     * POST /api/auth/refresh
     *
     * 优先从 Cookie 读取 refresh token（Web SPA），
     * Cookie 不存在时从 Request Body 读取（Flutter 客户端）。
     */
    @PostMapping(
            value = "/refresh",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<LoginResponse> refresh(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestBody(required = false) RefreshRequest body
    ) {
        String refreshToken = extractRefreshToken(request, body);
        String deviceInfo = request.getHeader("X-Device-Info") != null
                ? request.getHeader("X-Device-Info")
                : "web";

        log.debug("刷新请求: device={}", deviceInfo);
        LoginResponse result = authService.refresh(refreshToken, deviceInfo);
        setRefreshCookie(response, result.refreshToken());
        return ApiResponse.ok(result);
    }

    /**
     * 获取当前用户信息。
     *
     * GET /api/auth/me
     */
    @GetMapping(
            value = "/me",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<CurrentUserResponse> me() {
        return ApiResponse.ok(authService.currentUser());
    }

    /**
     * 登出。
     *
     * POST /api/auth/logout
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestBody(required = false) RefreshRequest body
    ) {
        String refreshToken = extractRefreshToken(request, body);
        authService.logout(refreshToken);
        clearRefreshCookie(response);
        return ApiResponse.ok(null);
    }

    // ========== Cookie 工具方法 ==========

    /**
     * 设置 HttpOnly Refresh Token Cookie。
     *
     * 属性说明：
     * - HttpOnly：JavaScript 不可读（防 XSS）
     * - Secure：生产环境仅 HTTPS
     * - SameSite=Strict：防 CSRF
     * - Path=/api/auth：仅认证端点携带，减少暴露面
     * - Max-Age=7天：与 token 有效期一致
     */
    private void setRefreshCookie(HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(REFRESH_COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setSecure(false);  // 开发环境 HTTP，生产改为 true
        cookie.setPath(COOKIE_PATH);
        cookie.setMaxAge(7 * 24 * 60 * 60);  // 7 天
        cookie.setAttribute("SameSite", "Strict");
        response.addCookie(cookie);
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(REFRESH_COOKIE_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setPath(COOKIE_PATH);
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    /**
     * 提取 refresh token：优先 Cookie → Request Body。
     */
    private String extractRefreshToken(HttpServletRequest request, RefreshRequest body) {
        // 1. 尝试从 Cookie 获取
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (REFRESH_COOKIE_NAME.equals(cookie.getName())
                        && cookie.getValue() != null
                        && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }

        // 2. 回退到 Request Body
        if (body != null && body.refreshToken() != null && !body.refreshToken().isBlank()) {
            return body.refreshToken();
        }

        return null;
    }
}
```

- [ ] **Step 2: 编译验证**

```bash
mvn compile
```

---

### Task 9: 创建 CurrentUser 工具类 + 集成 DeveloperGameService

**Files:**
- Create: `src/main/java/com/seibox/seibox/common/CurrentUser.java`
- Modify: `src/main/java/com/seibox/seibox/store/developer/DeveloperGameService.java`
- Modify: `src/main/java/com/seibox/seibox/store/developer/DeveloperStoreController.java`

- [ ] **Step 1: 创建 CurrentUser 工具类**

```java
package com.seibox.seibox.common;

import com.seibox.seibox.auth.JwtAuthenticationFilter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 从 Spring Security 上下文获取当前登录用户信息。
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * 获取当前用户 ID。
     *
     * @throws IllegalStateException 如果用户未认证
     */
    public static Long requireUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new IllegalStateException("当前请求未认证");
        }
        if (auth.getPrincipal() instanceof Long userId) {
            return userId;
        }
        throw new IllegalStateException("无法解析当前用户 ID");
    }

    /**
     * 获取当前用户 ID，未认证时返回 null。
     */
    public static Long getUserIdOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        if (auth.getPrincipal() instanceof Long userId) return userId;
        return null;
    }

    /**
     * 获取 TokenUser 详情。
     */
    public static JwtAuthenticationFilter.TokenUser getUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        if (auth.getDetails() instanceof JwtAuthenticationFilter.TokenUser user) return user;
        return null;
    }
}
```

- [ ] **Step 2: 修改 DeveloperGameService —— 替换硬编码 developerId**

修改 `DeveloperGameService.java`，将 `DEFAULT_DEVELOPER_ID` 替换为从认证上下文获取：

```java
// 删除这行：
// private static final long DEFAULT_DEVELOPER_ID = 1L;

// 删除 defaultDeveloperId() 静态方法

// 在所有使用 DEFAULT_DEVELOPER_ID 的地方替换为：
private long currentDeveloperId() {
    return CurrentUser.requireUserId();
}

// createGame 中的 ps.setLong(3, DEFAULT_DEVELOPER_ID) 改为：
ps.setLong(3, currentDeveloperId());

// archiveGame 中所有 DEFAULT_DEVELOPER_ID 替换为 currentDeveloperId()
// restoreGame 中所有 DEFAULT_DEVELOPER_ID 替换为 currentDeveloperId()
```

- [ ] **Step 3: 修改 DeveloperStoreController —— 替换硬编码 developerId**

在 `listGames` 方法中，所有 `DeveloperGameService.defaultDeveloperId()` 替换为 `CurrentUser.requireUserId()`。

- [ ] **Step 4: 编译验证**

```bash
mvn compile
```

---

### Task 10: 定时清理过期 Refresh Token

**Files:**
- Modify: `src/main/java/com/seibox/seibox/SeiBoxApplication.java`（无需修改，已有 `@EnableScheduling`）
- Create: `src/main/java/com/seibox/seibox/auth/RefreshTokenCleanupJob.java`

- [ ] **Step 1: 创建清理任务**

```java
package com.seibox.seibox.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时清理过期的 refresh token 记录。
 * 每小时执行一次。
 */
@Component
public class RefreshTokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);

    private final RefreshTokenService refreshTokenService;

    public RefreshTokenCleanupJob(RefreshTokenService refreshTokenService) {
        this.refreshTokenService = refreshTokenService;
    }

    @Scheduled(fixedRate = 3_600_000) // 每小时
    public void cleanExpiredTokens() {
        int deleted = refreshTokenService.cleanExpired();
        if (deleted > 0) {
            log.debug("清理过期 refresh token: {} 条", deleted);
        }
    }
}
```

- [ ] **Step 2: 编译验证 + 运行全部测试**

```bash
mvn clean test
```

预期：所有现有测试通过。Spring Security 引入后可能需要调整测试配置。

---

## 三、Phase 3: 后端测试

### Task 11: 认证模块测试

**Files:**
- Create: `src/test/java/com/seibox/seibox/auth/AuthIntegrationTest.java`
- Modify: `src/test/resources/application.yml`（如果需要 Testcontainers 或嵌入式 PostgreSQL）

- [ ] **Step 1: 编写认证集成测试**

```java
package com.seibox.seibox.auth;

import com.seibox.seibox.auth.dto.LoginRequest;
import com.seibox.seibox.auth.dto.LoginResponse;
import com.seibox.seibox.auth.dto.RegisterRequest;
import com.seibox.seibox.common.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM mini_refresh_token");
        jdbc.update("DELETE FROM mini_developer_profile");
        jdbc.update("DELETE FROM mini_game_version");
        jdbc.update("DELETE FROM mini_file_object");
        jdbc.update("DELETE FROM mini_game");
        jdbc.update("DELETE FROM mini_user");
    }

    // ========== 注册 ==========

    @Test
    void register_shouldCreateUserAndReturnTokens() {
        var request = new RegisterRequest("testuser", "password123", "TestNick");

        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/register", request, ApiResponse.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        // 验证数据库中确实有该用户（密码已 BCrypt 哈希，不是明文）
        String storedPw = jdbc.queryForObject(
                "SELECT password FROM mini_user WHERE username = ?", String.class, "testuser"
        );
        assertThat(storedPw).startsWith("$2a$"); // BCrypt 前缀
    }

    @Test
    void register_shouldRejectDuplicateUsername() {
        restTemplate.postForEntity("/api/auth/register",
                new RegisterRequest("dup", "pass123", "Dup"), ApiResponse.class);
        var response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest("dup", "other456", "Dup2"), ApiResponse.class
        );
        assertThat(response.getBody().code()).isNotEqualTo(0);
    }

    @Test
    void register_shouldRejectShortPassword() {
        var response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest("user", "12345", "Nick"), ApiResponse.class
        );
        assertThat(response.getBody().code()).isNotEqualTo(0);
    }

    // ========== 登录 ==========

    @Test
    void login_shouldReturnTokensForValidCredentials() {
        // 先注册
        registerUser("logintest", "password123");

        var request = new LoginRequest("logintest", "password123");
        ResponseEntity<ApiResponse> response = restTemplate.postForEntity(
                "/api/auth/login", request, ApiResponse.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().code()).isEqualTo(0);
    }

    @Test
    void login_shouldRejectWrongPassword() {
        registerUser("wrongpw", "correct");
        var response = restTemplate.postForEntity(
                "/api/auth/login",
                new LoginRequest("wrongpw", "wrong"), ApiResponse.class
        );
        assertThat(response.getBody().code()).isNotEqualTo(0);
    }

    // ========== 受保护端点 ==========

    @Test
    void developerApi_shouldRejectWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                "/api/developer/games", String.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void developerApi_shouldAcceptValidToken() {
        String token = loginAndGetAccessToken("devtest", "password123");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/developer/games", HttpMethod.GET,
                new HttpEntity<>(headers), String.class
        );

        assertThat(response.getStatusCode()).isNotEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ========== Token 刷新 ==========

    @Test
    void refresh_shouldIssueNewTokenPair() {
        String refreshToken = registerAndGetRefreshToken("refreshuser", "pass123");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"refreshToken\":\"" + refreshToken + "\"}";
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/api/auth/refresh",
                new HttpEntity<>(body, headers), String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void refresh_shouldRejectReusedToken() {
        String refreshToken = registerAndGetRefreshToken("replayuser", "pass123");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"refreshToken\":\"" + refreshToken + "\"}";

        // 第一次刷新 → 成功
        restTemplate.postForEntity("/api/auth/refresh",
                new HttpEntity<>(body, headers), String.class);

        // 第二次用同一个 token → 失败（重放攻击）
        ResponseEntity<String> response2 = restTemplate.postForEntity(
                "/api/auth/refresh",
                new HttpEntity<>(body, headers), String.class
        );
        assertThat(response2.getBody()).contains("REPLAY");
    }

    // ========== /me ==========

    @Test
    void me_shouldReturnCurrentUser() {
        String token = loginAndGetAccessToken("meuser", "pass123");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/auth/me", HttpMethod.GET,
                new HttpEntity<>(headers), String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("meuser");
    }

    // ========== 辅助方法 ==========

    private void registerUser(String username, String password) {
        restTemplate.postForEntity("/api/auth/register",
                new RegisterRequest(username, password, username), ApiResponse.class);
    }

    private String loginAndGetAccessToken(String username, String password) {
        registerUser(username, password);
        ResponseEntity<LoginResponse> response = restTemplate.postForEntity(
                "/api/auth/login",
                new LoginRequest(username, password), LoginResponse.class
        );
        return response.getBody().accessToken();
    }

    private String registerAndGetRefreshToken(String username, String password) {
        ResponseEntity<LoginResponse> response = restTemplate.postForEntity(
                "/api/auth/register",
                new RegisterRequest(username, password, username), LoginResponse.class
        );
        return response.getBody().refreshToken();
    }
}
```

- [ ] **Step 2: 运行测试**

```bash
mvn test -Dtest=AuthIntegrationTest
```

预期：注册/登录/404/刷新/me 全部通过。

---

## 四、Phase 4: 前端认证改造

### Task 12: 创建前端认证 API 层

**Files:**
- Create: `src/services/auth.ts`
- Modify: `src/services/api.ts`

- [ ] **Step 1: 创建 auth.ts**

创建 `dev-portal/src/services/auth.ts`：

```typescript
/**
 * 认证 API 服务层。
 *
 * 设计原则：
 * - Access Token 仅存 JS 内存变量，不持久化（关标签页即丢）
 * - Refresh Token 由 HttpOnly Cookie 自动管理（浏览器原生携带）
 * - 页面刷新后通过 /api/auth/refresh 静默恢复 access token
 */

const AUTH_BASE = '/api/auth';

export interface LoginPayload {
  username: string;
  password: string;
}

export interface AuthTokens {
  accessToken: string;
  refreshToken: string; // 仅 Flutter 使用，Web 端忽略此字段
  userId: number;
  nickname: string;
  role: string;
}

/** 内存中的 access token（不持久化） */
let accessToken: string | null = null;
let currentUserId: number | null = null;
let currentNickname: string | null = null;

/** 正在进行的刷新请求（防并发） */
let refreshPromise: Promise<boolean> | null = null;

export function getAccessToken(): string | null {
  return accessToken;
}

export function getCurrentUserId(): number | null {
  return currentUserId;
}

export function getCurrentNickname(): string | null {
  return currentNickname;
}

/**
 * 登录。
 * refresh token 由服务端 Set-Cookie 自动存储，前端不触碰。
 */
export async function login(payload: LoginPayload): Promise<AuthTokens> {
  const res = await fetch(`${AUTH_BASE}/login`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Device-Info': 'web',
    },
    credentials: 'include', // 关键：接收并存储 HttpOnly Cookie
    body: JSON.stringify(payload),
  });

  const json = await res.json();
  if (!res.ok || json.code !== 0) {
    throw new Error(json.message || '登录失败');
  }

  const tokens: AuthTokens = json.data;
  accessToken = tokens.accessToken;
  currentUserId = tokens.userId;
  currentNickname = tokens.nickname;

  return tokens;
}

/**
 * 静默刷新 access token（通过 Cookie 中的 refresh token）。
 * 页面刷新时调用此方法恢复会话。
 */
export async function refreshAccessToken(): Promise<boolean> {
  // 防并发刷新
  if (refreshPromise) return refreshPromise;

  refreshPromise = (async () => {
    try {
      const res = await fetch(`${AUTH_BASE}/refresh`, {
        method: 'POST',
        credentials: 'include', // 自动携带 refresh_token Cookie
        headers: { 'X-Device-Info': 'web' },
      });

      const json = await res.json();
      if (!res.ok || json.code !== 0) {
        accessToken = null;
        currentUserId = null;
        return false;
      }

      accessToken = json.data.accessToken;
      currentUserId = json.data.userId;
      currentNickname = json.data.nickname;
      return true;
    } catch {
      accessToken = null;
      currentUserId = null;
      return false;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

/**
 * 登出。
 */
export async function logout(): Promise<void> {
  try {
    await fetch(`${AUTH_BASE}/logout`, {
      method: 'POST',
      credentials: 'include',
    });
  } finally {
    accessToken = null;
    currentUserId = null;
    currentNickname = null;
  }
}

/**
 * 获取当前用户信息。
 */
export async function fetchCurrentUser() {
  const res = await apiFetch(`${AUTH_BASE}/me`);
  return res;
}

/**
 * 带认证头的 fetch 封装。
 * 自动注入 Authorization 头，401 时自动刷新重试一次。
 */
export async function apiFetch(url: string, options: RequestInit = {}): Promise<any> {
  const headers: Record<string, string> = {
    ...((options.headers as Record<string, string>) || {}),
  };

  if (accessToken) {
    headers['Authorization'] = `Bearer ${accessToken}`;
  }

  let res = await fetch(url, {
    ...options,
    headers,
    credentials: 'include',
  });

  // 401 → 尝试刷新 token 后重放
  if (res.status === 401 && accessToken) {
    const refreshed = await refreshAccessToken();
    if (refreshed) {
      headers['Authorization'] = `Bearer ${accessToken}`;
      res = await fetch(url, {
        ...options,
        headers,
        credentials: 'include',
      });
    }
  }

  // 仍然 401 → 跳转登录
  if (res.status === 401) {
    accessToken = null;
    currentUserId = null;
    window.location.href = '/developer/login';
    throw new Error('会话已过期，请重新登录');
  }

  const json = await res.json();
  if (!res.ok || json.code !== 0) {
    throw new Error(json.message || '请求失败');
  }

  return json.data;
}
```

- [ ] **Step 2: 修改 api.ts —— 使用 apiFetch 替代裸 fetch**

修改 `dev-portal/src/services/api.ts`：

将文件顶部的 `request<T>` 函数和所有 `fetch` 调用改为使用 `auth.ts` 导出的 `apiFetch`：

```typescript
// 文件顶部加导入
import { apiFetch } from './auth';

// 删除原 request 函数，或改为调用 apiFetch
async function request<T>(url: string, options?: RequestInit): Promise<T> {
  return apiFetch(url, options);
}

// 其余 API 函数（listGames, inspectPackage, publishVersion 等）保持不变，
// 它们已通过 request() 间接使用 apiFetch，自动携带认证头
```

`inspectPackage` 中的裸 `fetch` 调用也需要改为使用 `apiFetch`——但由于它需要发送 `FormData`（非 JSON），需要特殊处理：

```typescript
export async function inspectPackage(file: File): Promise<InspectResult> {
  const formData = new FormData();
  formData.append('file', file);

  // 使用 apiFetch 风格的调用，但不解析 JSON body（因为响应仍是 JSON）
  const headers: Record<string, string> = {};
  if (getAccessToken()) {
    headers['Authorization'] = `Bearer ${getAccessToken()}`;
  }

  const res = await fetch(`${BASE_URL}/packages/inspect`, {
    method: 'POST',
    headers,
    body: formData,
    credentials: 'include',
  });

  // ... 其余错误处理保持不变
}
```

- [ ] **Step 3: 验证编译**

```bash
cd E:\claude\project\SeiBox\projects\seibox\dev-portal
pnpm install
pnpm run lint -- --quiet
```

---

### Task 13: 创建登录页面

**Files:**
- Create: `src/pages/Login/index.tsx`
- Create: `src/pages/Login/index.css`

- [ ] **Step 1: 创建登录页面组件**

创建 `dev-portal/src/pages/Login/index.tsx`：

```tsx
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'umi';
import { Form, Input, Button, Card, Typography, message } from 'antd';
import { UserOutlined, LockOutlined, CloudUploadOutlined } from '@ant-design/icons';
import { login } from '@/services/auth';
import './index.css';

const { Title, Text } = Typography;

export default function LoginPage() {
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  const onFinish = async (values: { username: string; password: string }) => {
    setLoading(true);
    try {
      await login(values);
      message.success('登录成功');
      const redirect = searchParams.get('redirect') || '/release-studio';
      navigate(redirect);
    } catch (err: any) {
      message.error(err.message || '登录失败');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-container">
      <Card className="login-card" bordered={false}>
        <div className="login-header">
          <CloudUploadOutlined className="login-logo" />
          <Title level={3}>SeiBox 开发者门户</Title>
          <Text type="secondary">使用 SeiBox 账号登录</Text>
        </div>

        <Form
          name="login"
          size="large"
          onFinish={onFinish}
          autoComplete="off"
        >
          <Form.Item
            name="username"
            rules={[{ required: true, message: '请输入用户名' }]}
          >
            <Input
              prefix={<UserOutlined />}
              placeholder="用户名"
              autoFocus
            />
          </Form.Item>

          <Form.Item
            name="password"
            rules={[{ required: true, message: '请输入密码' }]}
          >
            <Input.Password
              prefix={<LockOutlined />}
              placeholder="密码"
            />
          </Form.Item>

          <Form.Item>
            <Button type="primary" htmlType="submit" loading={loading} block>
              登 录
            </Button>
          </Form.Item>
        </Form>

        <div className="login-footer">
          <Text type="secondary" style={{ fontSize: 12 }}>
            还没有账号？请在 SeiBox 客户端中注册后使用同一账号登录
          </Text>
        </div>
      </Card>
    </div>
  );
}
```

创建 `dev-portal/src/pages/Login/index.css`：

```css
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

.login-card {
  width: 400px;
  border-radius: 20px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.15);
}

.login-header {
  text-align: center;
  margin-bottom: 32px;
}

.login-logo {
  font-size: 48px;
  color: #1677ff;
  margin-bottom: 16px;
}

.login-footer {
  text-align: center;
  margin-top: 16px;
}
```

- [ ] **Step 2: 注册路由**

修改 `.umirc.ts`，在 `routes` 数组最前面加入登录路由：

```ts
routes: [
  {
    path: '/login',
    component: './Login',
    name: '登录',
    hideInMenu: true,
    layout: false,  // 登录页不使用 ProLayout 布局
  },
  { path: '/', redirect: '/release-studio' },
  // ... 其余路由保持不变
],
```

- [ ] **Step 3: 验证页面**

```bash
pnpm dev
# 访问 http://localhost:8000/developer/login
# 应该看到登录表单页面（独立布局，无侧边菜单栏）
```

---

### Task 14: 创建认证门控 —— app.tsx + useAuth

**Files:**
- Create: `src/app.tsx`
- Create: `src/hooks/useAuth.ts`
- Modify: `src/layouts/index.tsx`

- [ ] **Step 1: 创建 useAuth hook**

创建 `dev-portal/src/hooks/useAuth.ts`：

```typescript
import { useState, useEffect, useCallback } from 'react';
import { refreshAccessToken, logout as apiLogout, getAccessToken } from '@/services/auth';

interface AuthState {
  isAuthenticated: boolean;
  isLoading: boolean;
  userId: number | null;
  nickname: string | null;
}

/**
 * 认证状态 hook。
 *
 * 挂载时尝试通过 Cookie refresh token 恢复会话。
 */
export function useAuth(): AuthState & { logout: () => Promise<void> } {
  const [state, setState] = useState<AuthState>({
    isAuthenticated: false,
    isLoading: true,
    userId: null,
    nickname: null,
  });

  // 挂载时静默恢复会话
  useEffect(() => {
    let cancelled = false;

    (async () => {
      // 如果已有 access token（同一标签页内），跳过恢复
      if (getAccessToken()) {
        setState({
          isAuthenticated: true,
          isLoading: false,
          userId: null,
          nickname: null,
        });
        return;
      }

      const ok = await refreshAccessToken();
      if (!cancelled) {
        setState({
          isAuthenticated: ok,
          isLoading: false,
          userId: null,
          nickname: null,
        });
      }
    })();

    return () => { cancelled = true; };
  }, []);

  const logout = useCallback(async () => {
    await apiLogout();
    setState({
      isAuthenticated: false,
      isLoading: false,
      userId: null,
      nickname: null,
    });
  }, []);

  return { ...state, logout };
}
```

- [ ] **Step 2: 创建 app.tsx 运行时配置**

创建 `dev-portal/src/app.tsx`：

```typescript
import type { RuntimeConfig } from 'umi';

/**
 * Umi 运行时配置。
 *
 * 在应用初始化时检查认证状态。
 * 未认证用户访问需要登录的页面时重定向到 /login。
 */
export function onRouteChange({ location, navigate }: any) {
  const { pathname } = location;

  // 登录页不需要检查认证
  if (pathname === '/login' || pathname.startsWith('/login')) {
    return;
  }

  // 其他页面：TODO 检查是否有有效的 access token
  // （实际认证状态由 useAuth hook 在 layout 层管理）
}
```

- [ ] **Step 3: 修改 layouts/index.tsx —— 加入认证门控**

修改 `dev-portal/src/layouts/index.tsx`，在 `BasicLayout` 组件开头加入认证检查：

```tsx
import { Outlet, useLocation, useNavigate, history } from 'umi';
import { ProLayout, PageLoading } from '@ant-design/pro-components';
import { ConfigProvider, Dropdown, Avatar, Space, Typography } from 'antd';
import {
  CloudUploadOutlined,
  DashboardOutlined,
  AppstoreOutlined,
  LogoutOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { useAuth } from '@/hooks/useAuth';

// ... routes 定义保持不变 ...

export default function BasicLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const { isAuthenticated, isLoading, nickname, logout } = useAuth();

  // 加载中 → 全屏 spinner
  if (isLoading) {
    return <PageLoading />;
  }

  // 未认证 → 跳转登录
  if (!isAuthenticated) {
    navigate(`/login?redirect=${encodeURIComponent(location.pathname)}`);
    return <PageLoading />;
  }

  // 已认证 → 正常布局
  return (
    <ConfigProvider
      theme={{
        /* ... 保持不变 ... */
      }}
    >
      <ProLayout
        /* ... 保持不变 ... */
        // 右上角用户头像 + 登出
        headerRender={() => (
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              height: 56,
              padding: '0 24px',
            }}
          >
            <Typography.Text strong>SeiBox 开发者门户</Typography.Text>
            <Dropdown
              menu={{
                items: [
                  {
                    key: 'logout',
                    icon: <LogoutOutlined />,
                    label: '退出登录',
                    onClick: async () => {
                      await logout();
                      navigate('/login');
                    },
                  },
                ],
              }}
            >
              <Space style={{ cursor: 'pointer' }}>
                <Avatar size="small" icon={<UserOutlined />} />
                <Typography.Text>{nickname || '开发者'}</Typography.Text>
              </Space>
            </Dropdown>
          </div>
        )}
      >
        <Outlet />
      </ProLayout>
    </ConfigProvider>
  );
}
```

**要点**：`ProLayout` 的 `headerRender` 原本返回 `null`（无顶栏），现在改为显示用户名和登出入口。页面整体仍保持侧边菜单布局。

- [ ] **Step 4: 修改 .umirc.ts —— 登录页不使用 layout**

确认 `.umirc.ts` 中登录路由已设置 `layout: false`（在 Task 12 中已添加）。

- [ ] **Step 5: 验证**

```bash
pnpm dev
# 访问 http://localhost:8000/developer/
# 预期：未登录时自动跳转 /developer/login
# 登录成功后跳转 /developer/release-studio
# 右上角显示用户名 + 可登出
```

---

## 五、Phase 5: 集成验证

### Task 15: 端到端集成验证

- [ ] **Step 1: 启动基础服务**

```bash
# 1. 启动 PostgreSQL
docker compose up -d postgres

# 2. 启动后端
cd E:\claude\project\SeiBox\projects\seibox\box-backend
mvn spring-boot:run
# 确认启动日志无异常，API 监听 8081

# 3. 启动前端开发服务器
cd E:\claude\project\SeiBox\projects\seibox\dev-portal
pnpm dev
# 确认 http://localhost:8000 正常
```

- [ ] **Step 2: 验证清单**

**后端 API：**

| # | 验证项 | 预期 |
|---|--------|------|
| 1 | `POST /api/auth/register` 注册新用户 | 201 → `{ accessToken, refreshToken, ... }` |
| 2 | `POST /api/auth/register` 重复用户名 | 400 → `AUTH_USERNAME_TAKEN` |
| 3 | `POST /api/auth/login` 正确密码 | 200 → `{ accessToken, refreshToken, ... }` + `Set-Cookie` |
| 4 | `POST /api/auth/login` 错误密码 | 400 → `AUTH_INVALID_CREDENTIALS` |
| 5 | `POST /api/auth/refresh` 有效 refresh token | 200 → 新 token pair |
| 6 | `POST /api/auth/refresh` 重复使用同一 token | 400 → `AUTH_REFRESH_REPLAY` |
| 7 | `GET /api/auth/me` 带有效 access token | 200 → 用户信息 |
| 8 | `GET /api/auth/me` 无 token | 403 → 拒绝 |
| 9 | `GET /api/developer/games` 带有效 token | 200 → 游戏列表（仅当前开发者的） |
| 10 | `GET /api/developer/games` 无 token | 401 → 拒绝 |
| 11 | `POST /api/auth/logout` | 200 → refresh token 被撤销 |

**前端：**

| # | 验证项 | 预期 |
|---|--------|------|
| 1 | 首次访问 `/developer/` | 重定向到 `/developer/login` |
| 2 | 输入账号密码登录 | 跳回 `/developer/release-studio`，显示用户名 |
| 3 | 刷新页面 (F5) | 不跳登录，静默恢复会话 |
| 4 | 点击登出 | 清空状态，跳回登录页 |
| 5 | 访问 `/api/developer/games` | 游戏列表正常加载 |
| 6 | 上传发布流程 | inspect → publish 全程带认证头 |

**端到端：**

| # | 验证项 | 预期 |
|---|--------|------|
| 1 | 注册 → 登录 → 上传游戏包 → 发布 → 版本列表 | 全程无报错 |
| 2 | 登出后访问开发者接口 | 被拒绝 |

- [ ] **Step 3: 运行全部测试**

```bash
mvn test
# 预期：全部测试通过（包括新增的 AuthIntegrationTest）
```

---

## 六、后续扩展点

本计划覆盖 MVP 最小闭环。以下功能已预留扩展点：

| 功能 | 预留 | 后续做法 |
|------|------|---------|
| 开发者入驻审核 | `mini_developer_profile.status` 字段 | 加 `POST /api/developer/apply` 端点 + 审核页 |
| 角色鉴权 | JWT `role` claim + SecurityConfig `.hasRole()` | `/api/admin/**` → `ROLE_ADMIN` |
| 多设备会话 | `mini_refresh_token.device_info` | `/api/auth/sessions` 列表 + 单设备撤销 |
| 密码修改 | BCrypt 已就绪 | `PUT /api/auth/password` |
| OAuth2 登录 | Spring Security 原生支持 | 加 `oauth2Login()` 配置块 |
| 密钥轮换 | `mini_jwt_key` 表已在设计 Spec 中 | `/api/auth/.well-known/jwks.json` |
| Refresh Token 家族追踪 | `replaced_by_hash` 列已创建 | 完善 `RefreshTokenService` 重放检测逻辑 |

---

## 七、验证清单总览

### 后端
- [ ] `mvn compile` 通过（含 spring-boot-starter-security）
- [ ] V3 迁移在 PostgreSQL 中成功执行
- [ ] `POST /api/auth/register` 注册用户，密码为 BCrypt
- [ ] `POST /api/auth/login` 校验密码 + 返回 token pair + Set-Cookie
- [ ] `POST /api/auth/refresh` 刷新 token + 旧 token 撤销
- [ ] `POST /api/auth/refresh` 重放检测 → `AUTH_REFRESH_REPLAY`
- [ ] `GET /api/auth/me` 返回当前用户
- [ ] `GET /api/developer/games` 不带 token → 401
- [ ] `GET /api/developer/games` 带有效 token → 200，仅返回当前开发者游戏
- [ ] `GET /api/client/games/{id}/resolve` 公开访问 → 200
- [ ] `mvn test` 全部通过

### 前端
- [ ] `pnpm dev` 启动，访问 → 自动跳转登录页
- [ ] 登录成功后自动恢复目标页面
- [ ] 页面刷新 (F5) → 静默恢复会话，不跳登录
- [ ] API 请求自动携带 `Authorization: Bearer` 头
- [ ] 401 时自动刷新 token 并重放
- [ ] 刷新失败或登出 → 跳转登录页
- [ ] 右上角显示用户名 + 登出按钮
- [ ] `pnpm build` 构建成功
