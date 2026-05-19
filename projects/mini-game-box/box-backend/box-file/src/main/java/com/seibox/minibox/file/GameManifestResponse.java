package com.seibox.minibox.file;

import java.util.List;

public record GameManifestResponse(
    Long gameId,
    String version,
    String shellUrl,
    String shell,
    GameManifestBundle mainBundle,
    List<GameManifestChunk> chunks,
    List<String> preload,
    String manifestUrl
) {
}
