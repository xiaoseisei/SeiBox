package com.seibox.minibox.community;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CommunityService {

    private final Map<Long, CommunityPostRecord> posts = new LinkedHashMap<>();
    private final AtomicLong commentSequence = new AtomicLong(203);

    public CommunityService() {
        seedPosts();
    }

    public CommunityFeedResponse feed() {
        return new CommunityFeedResponse(
            posts.values().stream().map(CommunityPostRecord::toSummary).toList()
        );
    }

    public CommunityPostDetail detail(Long postId) {
        return getPost(postId).toDetail();
    }

    public CommunityPostDetail addComment(Long postId, CreateCommentRequest request) {
        CommunityPostRecord post = getPost(postId);
        CommunityComment comment = new CommunityComment(
            commentSequence.incrementAndGet(),
            request.authorName(),
            request.content(),
            "2026-05-18 20:30"
        );
        post.comments.add(comment);
        return post.toDetail();
    }

    private CommunityPostRecord getPost(Long postId) {
        CommunityPostRecord post = posts.get(postId);
        if (post == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "post not found");
        }
        return post;
    }

    private void seedPosts() {
        register(new CommunityPostRecord(
            1L,
            "Ming",
            "/static/avatars/community-1.png",
            "今天把像素冒险通关了，最后一关手感很好，很适合碎片时间来一局。",
            List.of("/static/community/pixel-1.png"),
            List.of("像素", "休闲", "像素冒险"),
            1L,
            "像素冒险",
            128,
            new ArrayList<>(List.of(
                new CommunityComment(201L, "A Ran", "我也在刷这款，手感很顺。", "2026-05-18 09:10"),
                new CommunityComment(202L, "Mo Bai", "午休来一局正合适。", "2026-05-18 10:05")
            )),
            "2026-05-18 08:45"
        ));

        register(new CommunityPostRecord(
            2L,
            "Box Girl",
            "/static/avatars/community-2.png",
            "星际守望的支付和背包链路已经能跑通，适合做闭环验证。",
            List.of("/static/community/event-1.png", "/static/community/event-2.png"),
            List.of("社区活动", "内购"),
            2L,
            "星际守望",
            76,
            new ArrayList<>(List.of(
                new CommunityComment(203L, "Guest123", "这个流程看起来很完整。", "2026-05-18 11:20")
            )),
            "2026-05-18 11:00"
        ));

        register(new CommunityPostRecord(
            3L,
            "Zhou",
            "/static/avatars/community-3.png",
            "谁想一起去研究隐藏关卡？我刚发现了一个秘密入口。",
            List.of(),
            List.of("攻略交流", "游戏讨论"),
            2L,
            "星际守望",
            54,
            new ArrayList<>(List.of()),
            "2026-05-18 12:18"
        ));
    }

    private void register(CommunityPostRecord post) {
        posts.put(post.id, post);
    }

    private static final class CommunityPostRecord {

        private final Long id;
        private final String authorName;
        private final String avatarUrl;
        private final String content;
        private final List<String> imageUrls;
        private final List<String> tags;
        private final Long gameId;
        private final String gameName;
        private final int likeCount;
        private final List<CommunityComment> comments;
        private final String createdAt;

        private CommunityPostRecord(
            Long id,
            String authorName,
            String avatarUrl,
            String content,
            List<String> imageUrls,
            List<String> tags,
            Long gameId,
            String gameName,
            int likeCount,
            List<CommunityComment> comments,
            String createdAt
        ) {
            this.id = id;
            this.authorName = authorName;
            this.avatarUrl = avatarUrl;
            this.content = content;
            this.imageUrls = List.copyOf(imageUrls);
            this.tags = List.copyOf(tags);
            this.gameId = gameId;
            this.gameName = gameName;
            this.likeCount = likeCount;
            this.comments = comments;
            this.createdAt = createdAt;
        }

        private CommunityPostSummary toSummary() {
            return new CommunityPostSummary(
                id,
                authorName,
                avatarUrl,
                content,
                imageUrls,
                tags,
                gameId,
                gameName,
                likeCount,
                comments.size(),
                createdAt
            );
        }

        private CommunityPostDetail toDetail() {
            return new CommunityPostDetail(
                id,
                authorName,
                avatarUrl,
                content,
                imageUrls,
                tags,
                gameId,
                gameName,
                likeCount,
                comments.size(),
                createdAt,
                List.copyOf(comments)
            );
        }
    }
}
