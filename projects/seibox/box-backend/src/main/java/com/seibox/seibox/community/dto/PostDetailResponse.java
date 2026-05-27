package com.seibox.seibox.community.dto;

import java.time.Instant;

public record PostDetailResponse(
        int id,
        String title,
        String content,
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
        Instant createdAt,
        Instant updatedAt
) {
}
