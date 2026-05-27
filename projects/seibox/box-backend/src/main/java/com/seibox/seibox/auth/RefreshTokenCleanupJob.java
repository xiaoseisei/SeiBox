package com.seibox.seibox.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);

    private final RefreshTokenService refreshTokenService;

    public RefreshTokenCleanupJob(RefreshTokenService refreshTokenService) {
        this.refreshTokenService = refreshTokenService;
    }

    @Scheduled(fixedRate = 3_600_000)
    public void cleanExpiredTokens() {
        int deleted = refreshTokenService.cleanExpired();
        if (deleted > 0) {
            log.debug("清理过期 refresh token: {} 条", deleted);
        }
    }
}
