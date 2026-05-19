package com.seibox.minibox.file;

public record GameVersionResponse(Long gameId, String version, String hash, String cachePolicy) {
}
