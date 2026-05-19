package com.seibox.minibox.auth;

public record CurrentUserResponse(
    Long userId,
    String username,
    String nickname,
    String avatarUrl
) {
}
