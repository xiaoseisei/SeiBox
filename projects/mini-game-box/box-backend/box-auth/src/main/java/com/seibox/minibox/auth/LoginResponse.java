package com.seibox.minibox.auth;

public record LoginResponse(String token, Long userId, String nickname) {
}
