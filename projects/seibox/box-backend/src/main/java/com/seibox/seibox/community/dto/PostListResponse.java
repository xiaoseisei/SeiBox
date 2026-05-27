package com.seibox.seibox.community.dto;

import java.time.Instant;

public record PostListResponse(
        int id,
        String title,
        String contentPreview,
        int categoryId,
        String categoryName,
        String categoryColor,
        long authorId,
        String authorNickname,
        int viewCount,
        int likeCount,
        int commentCount,
        boolean isPinned,
        boolean isEssence,
        boolean likedByCurrentUser,
        double hotScore,
        Instant createdAt,
        Instant lastCommentAt
) {
}
