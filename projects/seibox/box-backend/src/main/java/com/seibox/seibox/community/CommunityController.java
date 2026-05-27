package com.seibox.seibox.community;

import com.seibox.seibox.common.ApiResponse;
import com.seibox.seibox.community.dto.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/community")
public class CommunityController {

    private final CommunityService communityService;

    public CommunityController(CommunityService communityService) {
        this.communityService = communityService;
    }

    @GetMapping("/categories")
    public ApiResponse<List<CategoryResponse>> categories() {
        return ApiResponse.ok(communityService.listCategories());
    }

    @GetMapping("/posts")
    public ApiResponse<PostPageResponse> posts(
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "sort", defaultValue = "hot") String sort,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        return ApiResponse.ok(communityService.listPosts(category, sort, page, size));
    }

    @GetMapping("/posts/{id}")
    public ApiResponse<PostDetailResponse> postDetail(@PathVariable("id") int postId) {
        return ApiResponse.ok(communityService.getPostDetail(postId));
    }

    @GetMapping("/posts/{id}/comments")
    public ApiResponse<CommentPageResponse> comments(
            @PathVariable("id") int postId,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "50") int size
    ) {
        return ApiResponse.ok(communityService.listComments(postId, page, size));
    }

    @PostMapping("/posts")
    public ApiResponse<Void> createPost(@RequestBody CreatePostRequest request) {
        communityService.createPost(request);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/posts/{id}")
    public ApiResponse<Void> deletePost(@PathVariable("id") int postId) {
        communityService.deletePost(postId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/posts/{id}/like")
    public ApiResponse<Void> toggleLikePost(@PathVariable("id") int postId) {
        communityService.toggleLikePost(postId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/posts/{id}/comments")
    public ApiResponse<Void> createComment(
            @PathVariable("id") int postId,
            @RequestBody CreateCommentRequest request
    ) {
        communityService.createComment(postId, request);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/comments/{id}")
    public ApiResponse<Void> deleteComment(@PathVariable("id") int commentId) {
        communityService.deleteComment(commentId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/comments/{id}/like")
    public ApiResponse<Void> toggleLikeComment(@PathVariable("id") int commentId) {
        communityService.toggleLikeComment(commentId);
        return ApiResponse.ok(null);
    }
}
