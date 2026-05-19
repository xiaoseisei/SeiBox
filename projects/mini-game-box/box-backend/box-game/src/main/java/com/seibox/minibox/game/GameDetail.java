package com.seibox.minibox.game;

import java.util.List;

public record GameDetail(
    Long id,
    String name,
    String description,
    List<String> screenshots,
    List<String> tags,
    String startupStyle,
    String shellUrl,
    String manifestUrl,
    boolean supportsInstantLaunch,
    String launchUrl
) {
}
