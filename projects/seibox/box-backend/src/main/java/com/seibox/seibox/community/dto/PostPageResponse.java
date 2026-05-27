package com.seibox.seibox.community.dto;

import java.util.List;

public record PostPageResponse(
        List<PostListResponse> items,
        int page,
        int size,
        boolean hasMore
) {
}
