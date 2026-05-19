package com.seibox.minibox.save;

public record SavePayloadRequest(Integer saveVersion, String deviceId, String payload) {
}
