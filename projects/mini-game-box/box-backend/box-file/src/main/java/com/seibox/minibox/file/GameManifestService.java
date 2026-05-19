package com.seibox.minibox.file;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class GameManifestService {

    public GameManifestResponse loadManifest(Long gameId, String baseUrl) {
        GameAssetProfile profile = resolveProfile(gameId);
        String shellUrl = buildShellUrl(baseUrl, profile);
        String mainBundleUrl = buildMainBundleUrl(baseUrl, profile);
        String manifestUrl = UriComponentsBuilder.fromUriString(baseUrl)
            .path("/api/files/games/")
            .pathSegment(String.valueOf(profile.gameId()), "manifest")
            .build()
            .toUriString();

        return new GameManifestResponse(
            profile.gameId(),
            profile.version(),
            shellUrl,
            "index.html",
            new GameManifestBundle(mainBundleUrl, profile.hash(), profile.sizeBytes()),
            List.of(
                new GameManifestChunk(
                    "shared/game-box-bridge.js",
                    UriComponentsBuilder.fromUriString(baseUrl)
                        .path("/h5/shared/game-box-bridge.js")
                        .build()
                        .toUriString(),
                    "sha256-bridge-20260519",
                    true
                )
            ),
            List.of(
                "shared/game-box-bridge.js",
                profile.demoFolder() + "/index.html"
            ),
            manifestUrl
        );
    }

    public GameVersionResponse loadVersion(Long gameId) {
        GameAssetProfile profile = resolveProfile(gameId);
        return new GameVersionResponse(profile.gameId(), profile.version(), profile.hash(), "warm");
    }

    public Resource loadAsset(Long gameId, String name) {
        Path root = findH5Root().orElse(null);
        if (root == null) {
            return null;
        }

        GameAssetProfile profile = resolveProfile(gameId);
        Path asset = root.resolve(profile.demoFolder()).resolve("assets").resolve(name).normalize();
        if (!asset.startsWith(root) || !Files.exists(asset) || !Files.isRegularFile(asset)) {
            return null;
        }
        return new FileSystemResource(asset);
    }

    public MediaType resolveMediaType(String name) {
        String lowerName = name.toLowerCase();
        if (lowerName.endsWith(".js")) {
            return MediaType.valueOf("application/javascript");
        }
        if (lowerName.endsWith(".json")) {
            return MediaType.APPLICATION_JSON;
        }
        if (lowerName.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (lowerName.endsWith(".mp3")) {
            return MediaType.valueOf("audio/mpeg");
        }
        if (lowerName.endsWith(".html")) {
            return MediaType.TEXT_HTML;
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    private String buildShellUrl(String baseUrl, GameAssetProfile profile) {
        return UriComponentsBuilder.fromUriString(baseUrl)
            .path("/h5/")
            .path(profile.demoFolder())
            .path("/index.html")
            .queryParam("gameId", profile.gameId())
            .queryParam("manifestUrl", UriComponentsBuilder.fromUriString(baseUrl)
                .path("/api/files/games/")
                .pathSegment(String.valueOf(profile.gameId()), "manifest")
                .build()
                .toUriString())
            .queryParam("version", profile.version())
            .queryParam("entryMode", "instant")
            .build()
            .toUriString();
    }

    private String buildMainBundleUrl(String baseUrl, GameAssetProfile profile) {
        return UriComponentsBuilder.fromUriString(baseUrl)
            .path("/h5/")
            .path(profile.demoFolder())
            .path("/index.html")
            .queryParam("bundle", profile.version())
            .build()
            .toUriString();
    }

    private Optional<Path> findH5Root() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        for (Path cursor = current; cursor != null; cursor = cursor.getParent()) {
            Path candidate = cursor.resolve("h5-demos");
            if (Files.isDirectory(candidate)) {
                return Optional.of(candidate.toAbsolutePath().normalize());
            }
        }
        return Optional.empty();
    }

    private GameAssetProfile resolveProfile(Long gameId) {
        if (gameId != null && gameId == 2L) {
            return new GameAssetProfile(2L, "shop-game", "star-1.0.0", "sha256-star-1a2b3c", 120_000L);
        }
        return new GameAssetProfile(1L, "clicker-game", "pixel-1.0.0", "sha256-pixel-1a2b3c", 120_000L);
    }

    private record GameAssetProfile(Long gameId, String demoFolder, String version, String hash, Long sizeBytes) {
    }
}
