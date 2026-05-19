package com.seibox.minibox.community;

public record CommunityComment(
    Long id,
    String authorName,
    String content,
    String createdAt
) {
}
