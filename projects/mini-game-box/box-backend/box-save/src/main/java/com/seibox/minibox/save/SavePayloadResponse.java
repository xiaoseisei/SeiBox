package com.seibox.minibox.save;

public record SavePayloadResponse(Long gameId, Integer saveVersion, String payload) {
}
