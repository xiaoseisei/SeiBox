package com.seibox.minibox.auth;

import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final JwtService jwtService;
    private static final CurrentUserResponse DEMO_USER = new CurrentUserResponse(
        1L,
        "demo",
        "SeiBox Player",
        "/static/avatars/demo.png"
    );

    public AuthService(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        if (!"demo".equals(request.username()) || !"123456".equals(request.password())) {
            throw new IllegalArgumentException("invalid credentials");
        }

        CurrentUserResponse currentUser = currentUser();
        return new LoginResponse(
            jwtService.issueToken(currentUser.userId(), currentUser.username()),
            currentUser.userId(),
            currentUser.username()
        );
    }

    public CurrentUserResponse currentUser() {
        return DEMO_USER;
    }
}
