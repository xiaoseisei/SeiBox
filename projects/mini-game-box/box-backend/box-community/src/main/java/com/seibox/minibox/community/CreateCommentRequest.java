package com.seibox.minibox.community;

public record CreateCommentRequest(
    String authorName,
    String content
) {
}
