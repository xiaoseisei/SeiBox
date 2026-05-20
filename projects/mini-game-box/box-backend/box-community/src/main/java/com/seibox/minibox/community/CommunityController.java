package com.seibox.minibox.community;

import com.seibox.minibox.common.ApiResponse;
import com.seibox.minibox.common.CurrentUserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/posts")
public class CommunityController {

    private final CommunityService communityService;

    public CommunityController(CommunityService communityService) {
        this.communityService = communityService;
    }

    @GetMapping
    public ApiResponse<CommunityFeedResponse> feed() {
        return ApiResponse.ok(communityService.feed());
    }

    @GetMapping("/{postId}")
    public ApiResponse<CommunityPostDetail> detail(@PathVariable Long postId) {
        return ApiResponse.ok(communityService.detail(postId));
    }

    @PostMapping("/{postId}/comments")
    public ApiResponse<CommunityPostDetail> addComment(
        @PathVariable Long postId,
        @RequestBody CreateCommentRequest request
    ) {
        return ApiResponse.ok(communityService.addComment(CurrentUserContext.getUserId(), postId, request));
    }
}
