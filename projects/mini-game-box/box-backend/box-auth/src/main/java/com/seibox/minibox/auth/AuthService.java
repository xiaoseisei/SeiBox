package com.seibox.minibox.auth;

import com.seibox.minibox.auth.UserProfileRepository.UserProfile;
import com.seibox.minibox.common.CurrentUserContext;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final JwtService jwtService;
    private final UserProfileRepository userProfileRepository;

    public AuthService(JwtService jwtService, UserProfileRepository userProfileRepository) {
        this.jwtService = jwtService;
        this.userProfileRepository = userProfileRepository;
    }

    public LoginResponse login(LoginRequest request) {
        UserProfile user = userProfileRepository.findByUsername(request.username());
        if (user == null) {
            throw new IllegalArgumentException("invalid credentials");
        }

        String storedHash = user.passwordHash();
        // 支持 {noop} 前缀（Spring Security 明文标记），也支持直接明文比对
        String expected = storedHash != null && storedHash.startsWith("{noop}")
            ? storedHash.substring(6)
            : storedHash;
        if (!expected.equals(request.password())) {
            throw new IllegalArgumentException("invalid credentials");
        }

        return new LoginResponse(
            jwtService.issueToken(user.id(), user.username()),
            user.id(),
            user.nickname()
        );
    }

    public CurrentUserResponse currentUser() {
        Long currentUserId = CurrentUserContext.getUserId();
        if (currentUserId == null) {
            throw new IllegalStateException("current user missing");
        }

        UserProfile user = userProfileRepository.findById(currentUserId);
        if (user == null) {
            throw new IllegalStateException("current user not found");
        }
        return new CurrentUserResponse(
            user.id(),
            user.username(),
            user.nickname(),
            user.avatarUrl()
        );
    }
}
