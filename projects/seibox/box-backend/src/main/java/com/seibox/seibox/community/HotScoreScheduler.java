package com.seibox.seibox.community;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HotScoreScheduler {

    private final CommunityService communityService;

    public HotScoreScheduler(CommunityService communityService) {
        this.communityService = communityService;
    }

    @Scheduled(fixedDelay = 10 * 60 * 1000L)
    public void refreshHotScore() {
        communityService.refreshHotScores();
    }
}
