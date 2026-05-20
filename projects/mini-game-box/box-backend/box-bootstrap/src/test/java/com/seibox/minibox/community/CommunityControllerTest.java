package com.seibox.minibox.community;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seibox.minibox.EmbeddedPostgresTestSupport;
import com.seibox.minibox.MiniBoxSpringBootTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@MiniBoxSpringBootTest
@AutoConfigureMockMvc
class CommunityControllerTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void feedReturnsMixedCommunityPosts() throws Exception {
        mockMvc.perform(get("/api/posts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.posts[0].tags[0]").value("像素"))
            .andExpect(jsonPath("$.data.posts[1].tags[0]").value("社区活动"));
    }

    @Test
    void commentsCanBeAddedToPost() throws Exception {
        mockMvc.perform(post("/api/posts/1/comments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"authorName":"Test User","content":"I agree with this post."}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.commentCount").value(3))
            .andExpect(jsonPath("$.data.comments[2].authorName").value("Test User"));
    }
}
