package com.seibox.seibox.common;

import com.seibox.seibox.auth.JwtAuthenticationFilter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {

    private CurrentUser() {
    }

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

    public static Long getUserIdOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        if (auth.getPrincipal() instanceof Long userId) return userId;
        return null;
    }

    public static JwtAuthenticationFilter.TokenUser getUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return null;
        if (auth.getDetails() instanceof JwtAuthenticationFilter.TokenUser user) return user;
        return null;
    }
}
