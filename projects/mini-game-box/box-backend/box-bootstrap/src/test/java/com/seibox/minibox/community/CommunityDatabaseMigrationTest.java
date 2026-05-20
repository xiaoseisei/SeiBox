package com.seibox.minibox.community;

import static org.assertj.core.api.Assertions.assertThat;

import com.seibox.minibox.EmbeddedPostgresTestSupport;
import com.seibox.minibox.MiniBoxSpringBootTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MiniBoxSpringBootTest
class CommunityDatabaseMigrationTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private CommunityService communityService;

    @Test
    void feedShouldComeFromSeededCommunityPosts() {
        CommunityFeedResponse feed = communityService.feed();

        assertThat(feed.posts()).hasSizeGreaterThanOrEqualTo(3);
        assertThat(feed.posts().get(0).tags()).isNotEmpty();
    }

    @Test
    void addCommentShouldPersistOnPostDetail() {
        CommunityPostDetail detail = communityService.addComment(
            1L,
            1L,
            new CreateCommentRequest("Test User", "I like this post.")
        );

        assertThat(detail.comments()).anyMatch(comment -> "SeiBox Player".equals(comment.authorName()));
        assertThat(detail.commentCount()).isGreaterThanOrEqualTo(3);
    }
}
