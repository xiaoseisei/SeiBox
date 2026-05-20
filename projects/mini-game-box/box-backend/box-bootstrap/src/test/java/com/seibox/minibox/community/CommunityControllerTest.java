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

    private String loginAndGetToken() throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"demo","password":"123456"}
                        """))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        int tokenKeyIndex = response.indexOf("\"token\":\"");
        int tokenStart = tokenKeyIndex + 9;
        int tokenEnd = response.indexOf('"', tokenStart);
        return response.substring(tokenStart, tokenEnd);
    }

    @Test
    void feedReturnsMixedCommunityPosts() throws Exception {
        mockMvc.perform(get("/api/posts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.posts[0].authorName").value("SeiBox Player"))
            .andExpect(jsonPath("$.data.posts[0].tags[0]").isString())
            .andExpect(jsonPath("$.data.posts[1].tags[0]").isString());
    }

    @Test
    void commentsCanBeAddedToPost() throws Exception {
        String token = loginAndGetToken();

        mockMvc.perform(post("/api/posts/1/comments")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"authorName":"Test User","content":"I agree with this post."}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.commentCount").value(3))
            .andExpect(jsonPath("$.data.comments[2].authorName").value("SeiBox Player"));
    }

    @Test
    void addCommentRequiresBearerToken() throws Exception {
        mockMvc.perform(post("/api/posts/1/comments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"authorName":"Test User","content":"I agree with this post."}
                        """))
            .andExpect(status().isUnauthorized());
    }
}
