package com.seibox.minibox.launcher;

import java.util.UUID;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class LaunchService {

    private final LaunchSessionRepository launchSessionRepository;

    public LaunchService(LaunchSessionRepository launchSessionRepository) {
        this.launchSessionRepository = launchSessionRepository;
    }

    public LaunchPrepareResponse prepare(Long userId, LaunchRequest request, String baseUrl) {
        boolean shopGame = request.gameId() != null && request.gameId() == 2L;
        String launchPath = shopGame
            ? "/h5/shop-game/index.html"
            : "/h5/clicker-game/index.html";
        String manifestPath = "/api/files/games/" + resolveGameId(request.gameId()) + "/manifest";
        String version = shopGame ? "star-shell-1.0.0" : "pixel-shell-1.0.0";
        String entryMode = "instant";
        String cachePolicy = "warm";
        String mainPackageVersion = shopGame ? "star-1.0.0" : "pixel-1.0.0";
        String mainPackageHash = shopGame ? "sha256-star-1a2b3c" : "sha256-pixel-1a2b3c";
        List<String> preloadAssets = shopGame
            ? List.of("shared/game-box-bridge.js", "shop-game/index.html")
            : List.of("shared/game-box-bridge.js", "clicker-game/index.html");
        String shellUrl = UriComponentsBuilder.fromUriString(baseUrl)
            .path(launchPath)
            .queryParam("gameId", resolveGameId(request.gameId()))
            .queryParam("manifestUrl", UriComponentsBuilder.fromUriString(baseUrl).path(manifestPath).build().toUriString())
            .queryParam("version", version)
            .queryParam("entryMode", entryMode)
            .build()
            .toUriString();

        LaunchPrepareResponse response = new LaunchPrepareResponse(
            request.gameId(),
            UUID.randomUUID().toString(),
            shellUrl,
            shellUrl,
            UriComponentsBuilder.fromUriString(baseUrl).path(manifestPath).build().toUriString(),
            version,
            entryMode,
            "remote",
            cachePolicy,
            mainPackageVersion,
            mainPackageHash,
            preloadAssets,
            new ResourceInfo(
                shopGame ? 202L : 201L,
                null,
                null,
                null
            )
        );

        launchSessionRepository.save(userId, response);
        return response;
    }

    private Long resolveGameId(Long gameId) {
        return gameId != null ? gameId : 1L;
    }
}
