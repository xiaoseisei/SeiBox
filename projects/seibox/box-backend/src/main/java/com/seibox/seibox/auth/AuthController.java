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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private static final String REFRESH_COOKIE_NAME = "refresh_token";
    private static final String COOKIE_PATH = "/api/auth";

    private final AuthService authService;
    private final boolean cookieSecure;

    public AuthController(
            AuthService authService,
            @Value("${app.security.cookie-secure:false}") boolean cookieSecure
    ) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
    }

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
                ? request.getHeader("X-Device-Info") : "web";

        LoginResponse result = authService.refresh(refreshToken, deviceInfo);
        setRefreshCookie(response, result.refreshToken());
        return ApiResponse.ok(result);
    }

    @GetMapping(
            value = "/me",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<CurrentUserResponse> me() {
        return ApiResponse.ok(authService.currentUser());
    }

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

    private void setRefreshCookie(HttpServletResponse response, String token) {
        Cookie cookie = new Cookie(REFRESH_COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath(COOKIE_PATH);
        cookie.setMaxAge(7 * 24 * 60 * 60);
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

    private String extractRefreshToken(HttpServletRequest request, RefreshRequest body) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (REFRESH_COOKIE_NAME.equals(cookie.getName())
                        && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        if (body != null && body.refreshToken() != null && !body.refreshToken().isBlank()) {
            return body.refreshToken();
        }
        return null;
    }
}
