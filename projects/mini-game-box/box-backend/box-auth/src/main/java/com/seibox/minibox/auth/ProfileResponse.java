package com.seibox.minibox.auth;

import java.util.List;

public record ProfileResponse(
    Long userId,
    String username,
    String nickname,
    String avatarUrl,
    String bio,
    int walletBalanceFen,
    List<ProfileStat> stats,
    List<RecentGame> recentGames,
    List<RecentOrder> recentOrders
) {

    public record ProfileStat(String key, String label, String value) {
    }

    public record RecentGame(Long gameId, String gameName, String lastPlayedAt) {
    }

    public record RecentOrder(String orderNo, String title, String status, int amountFen) {
    }
}
