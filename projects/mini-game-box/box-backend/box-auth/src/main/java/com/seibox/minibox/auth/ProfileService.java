package com.seibox.minibox.auth;

import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProfileService {

    private final AuthService authService;

    public ProfileService(AuthService authService) {
        this.authService = authService;
    }

    public ProfileResponse loadMyProfile() {
        CurrentUserResponse user = authService.currentUser();
        return new ProfileResponse(
            user.userId(),
            user.username(),
            user.nickname(),
            user.avatarUrl(),
            "专注小游戏验证、支付闭环和 H5 启动链路，随时都能继续开一局。",
            8600,
            List.of(
                new ProfileResponse.ProfileStat("games", "游戏数", "12"),
                new ProfileResponse.ProfileStat("saves", "存档", "8"),
                new ProfileResponse.ProfileStat("orders", "内购订单", "3")
            ),
            List.of(
                new ProfileResponse.RecentGame(1L, "像素冒险", "2026-05-18 19:20"),
                new ProfileResponse.RecentGame(2L, "星际守望", "2026-05-18 18:05")
            ),
            List.of(
                new ProfileResponse.RecentOrder("IAP-20260518-0001", "新手金币包", "PAID", 600),
                new ProfileResponse.RecentOrder("IAP-20260518-0002", "体力补给包", "CREATED", 300)
            )
        );
    }
}
