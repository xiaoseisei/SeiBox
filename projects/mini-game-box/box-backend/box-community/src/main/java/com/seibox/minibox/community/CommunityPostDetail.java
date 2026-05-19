package com.seibox.minibox.community;

import java.util.List;

public record CommunityPostDetail(
    Long id,
    String authorName,
    String avatarUrl,
    String content,
    List<String> imageUrls,
    List<String> tags,
    Long gameId,
    String gameName,
    int likeCount,
    int commentCount,
    String createdAt,
    List<CommunityComment> comments
) {
}
