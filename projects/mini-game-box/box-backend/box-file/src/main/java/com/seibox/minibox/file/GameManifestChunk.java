package com.seibox.minibox.file;

public record GameManifestChunk(String name, String url, String hash, boolean critical) {
}
