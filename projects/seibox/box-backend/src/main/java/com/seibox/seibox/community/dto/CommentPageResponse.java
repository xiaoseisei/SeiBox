package com.seibox.seibox.community.dto;

import java.util.List;

public record CommentPageResponse(
        List<CommentResponse> items,
        int page,
        int size,
        boolean hasMore
) {
}
