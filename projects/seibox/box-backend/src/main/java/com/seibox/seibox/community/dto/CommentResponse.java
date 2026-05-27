package com.seibox.seibox.community.dto;

import java.time.Instant;

public record CommentResponse(
        int id,
        int postId,
        long authorId,
        String authorNickname,
        String content,
        int likeCount,
        boolean likedByCurrentUser,
        Instant createdAt
) {
}
