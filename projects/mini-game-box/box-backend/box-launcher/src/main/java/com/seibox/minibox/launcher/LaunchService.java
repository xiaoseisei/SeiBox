package com.seibox.minibox.launcher;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class LaunchService {

    public LaunchPrepareResponse prepare(LaunchRequest request, String baseUrl) {
        String launchPath = request.gameId() != null && request.gameId() == 2L
            ? "/h5/shop-game/index.html"
            : "/h5/clicker-game/index.html";

        return new LaunchPrepareResponse(
            request.gameId(),
            UUID.randomUUID().toString(),
            UriComponentsBuilder.fromUriString(baseUrl).path(launchPath).build().toUriString(),
            request.gameId() != null && request.gameId() == 2L ? "star-1.0.0" : "pixel-1.0.0",
            "remote",
            new ResourceInfo(
                request.gameId() != null && request.gameId() == 2L ? 202L : 201L,
                null,
                null,
                null
            )
        );
    }
}
