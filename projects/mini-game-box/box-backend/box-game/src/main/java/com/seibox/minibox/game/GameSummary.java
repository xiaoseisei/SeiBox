package com.seibox.minibox.game;

import java.util.List;

public record GameSummary(
    Long id,
    String name,
    String description,
    String coverUrl,
    List<String> tags,
    double score
) {
}
