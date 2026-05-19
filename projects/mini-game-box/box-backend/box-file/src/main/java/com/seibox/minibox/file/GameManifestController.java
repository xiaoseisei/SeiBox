package com.seibox.minibox.file;

import com.seibox.minibox.common.ApiResponse;
import java.io.IOException;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/files/games")
public class GameManifestController {

    private final GameManifestService gameManifestService;

    public GameManifestController(GameManifestService gameManifestService) {
        this.gameManifestService = gameManifestService;
    }

    @GetMapping("/{gameId}/manifest")
    public ApiResponse<GameManifestResponse> manifest(@PathVariable Long gameId) {
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
            .build()
            .toUriString();
        return ApiResponse.ok(gameManifestService.loadManifest(gameId, baseUrl));
    }

    @GetMapping("/{gameId}/version")
    public ApiResponse<GameVersionResponse> version(@PathVariable Long gameId) {
        return ApiResponse.ok(gameManifestService.loadVersion(gameId));
    }

    @GetMapping("/{gameId}/assets/{name}")
    public ResponseEntity<Resource> asset(@PathVariable Long gameId, @PathVariable String name) throws IOException {
        Resource resource = gameManifestService.loadAsset(gameId, name);
        if (resource == null || !resource.exists()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .header(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue())
                .build();
        }

        MediaType mediaType = gameManifestService.resolveMediaType(name);
        return ResponseEntity.ok()
            .contentType(mediaType)
            .header(HttpHeaders.CACHE_CONTROL, CacheControl.maxAge(60 * 5, java.util.concurrent.TimeUnit.SECONDS).cachePublic().getHeaderValue())
            .body(resource);
    }
}
