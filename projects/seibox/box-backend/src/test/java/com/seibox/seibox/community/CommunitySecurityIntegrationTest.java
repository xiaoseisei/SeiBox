package com.seibox.seibox.community;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seibox.seibox.auth.AuthService;
import com.seibox.seibox.auth.dto.LoginResponse;
import com.seibox.seibox.auth.dto.RegisterRequest;
import com.seibox.seibox.community.dto.CreatePostRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CommunitySecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthService authService;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM community_like");
        jdbc.update("DELETE FROM community_comment");
        jdbc.update("DELETE FROM community_post");
        jdbc.update("DELETE FROM mini_refresh_token");
        jdbc.update("DELETE FROM mini_user WHERE username LIKE 'community-test-%'");
    }

    @Test
    void communityReadsShouldStayPublicWhileWritesRequireAuthentication() throws Exception {
        long userId = seedUser("community-test-reader");
        int categoryId = jdbc.queryForObject(
                "SELECT id FROM community_category WHERE slug = 'guide' LIMIT 1",
                Integer.class
        );
        int postId = jdbc.queryForObject(
                """
                INSERT INTO community_post
                    (category_id, author_id, title, content, view_count, like_count, comment_count,
                     is_pinned, is_essence, hot_score, created_at, updated_at)
                VALUES (?, ?, ?, ?, 0, 0, 0, false, false, 0, now(), now())
                RETURNING id
                """,
                Integer.class,
                categoryId,
                userId,
                "Public Post",
                "Visible without login"
        );

        mockMvc.perform(get("/api/community/categories"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("guide")));

        mockMvc.perform(get("/api/community/posts/{id}", postId))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Public Post")));

        mockMvc.perform(delete("/api/community/posts/{id}", postId))
                .andExpect(status().isUnauthorized());

        String accessToken = registerAndGetAccessToken("community-test-writer");

        mockMvc.perform(
                        post("/api/community/posts")
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                        new CreatePostRequest(categoryId, "Authenticated", "allowed")
                                ))
                )
                .andExpect(status().isOk());
    }

    private long seedUser(String username) {
        return jdbc.queryForObject(
                """
                INSERT INTO mini_user (username, password, nickname, role)
                VALUES (?, ?, ?, 'user')
                RETURNING id
                """,
                Long.class,
                username,
                "{noop}password123",
                username
        );
    }

    private String registerAndGetAccessToken(String username) {
        LoginResponse response = authService.register(
                new RegisterRequest(username, "password123", username),
                "test-device"
        );
        return response.accessToken();
    }
}
