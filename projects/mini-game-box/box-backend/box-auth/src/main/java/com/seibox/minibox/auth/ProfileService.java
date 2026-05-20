package com.seibox.minibox.auth;

import com.seibox.minibox.auth.UserProfileRepository.UserProfile;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProfileService {

    private final AuthService authService;
    private final UserProfileRepository userProfileRepository;
    private final ProfileQueryRepository profileQueryRepository;

    public ProfileService(
        AuthService authService,
        UserProfileRepository userProfileRepository,
        ProfileQueryRepository profileQueryRepository
    ) {
        this.authService = authService;
        this.userProfileRepository = userProfileRepository;
        this.profileQueryRepository = profileQueryRepository;
    }

    public ProfileResponse loadMyProfile() {
        CurrentUserResponse user = authService.currentUser();
        UserProfile profile = userProfileRepository.findByUsername(user.username());
        ProfileQueryRepository.ProfileSnapshot snapshot = profileQueryRepository.loadSnapshot(profile.id());

        return new ProfileResponse(
            profile.id(),
            profile.username(),
            profile.nickname(),
            profile.avatarUrl(),
            profile.bio(),
            profile.walletBalanceFen(),
            List.of(
                new ProfileResponse.ProfileStat("games", "游戏数", String.valueOf(snapshot.gamesCount())),
                new ProfileResponse.ProfileStat("saves", "存档", String.valueOf(snapshot.savesCount())),
                new ProfileResponse.ProfileStat("orders", "内购订单", String.valueOf(snapshot.ordersCount()))
            ),
            snapshot.recentGames(),
            snapshot.recentOrders()
        );
    }
}
