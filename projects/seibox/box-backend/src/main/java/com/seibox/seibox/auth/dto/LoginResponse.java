package com.seibox.seibox.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        Long userId,
        String nickname,
        String role
) {
}
