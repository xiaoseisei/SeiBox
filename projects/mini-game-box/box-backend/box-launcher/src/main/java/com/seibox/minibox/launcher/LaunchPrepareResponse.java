package com.seibox.minibox.launcher;

import java.util.List;

public record LaunchPrepareResponse(
    Long gameId,
    String sessionId,
    String launchUrl,
    String shellUrl,
    String manifestUrl,
    String version,
    String entryMode,
    String startupMode,
    String cachePolicy,
    String mainPackageVersion,
    String mainPackageHash,
    List<String> preloadAssets,
    ResourceInfo resource
) {
}
