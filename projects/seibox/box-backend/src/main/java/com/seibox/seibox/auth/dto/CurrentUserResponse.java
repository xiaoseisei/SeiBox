package com.seibox.seibox.auth.dto;

public record CurrentUserResponse(
        Long userId,
        String username,
        String nickname,
        String avatarUrl,
        String role
) {
}
