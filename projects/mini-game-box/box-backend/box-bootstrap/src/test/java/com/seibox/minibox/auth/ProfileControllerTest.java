package com.seibox.minibox.auth;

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
class ProfileControllerTest extends EmbeddedPostgresTestSupport {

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
    void meRequiresBearerToken() throws Exception {
        mockMvc.perform(get("/api/profile/me"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsDatabaseBackedProfileSnapshot() throws Exception {
        String token = loginAndGetToken();

        mockMvc.perform(get("/api/profile/me")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nickname").value("SeiBox Player"))
            .andExpect(jsonPath("$.data.bio").value("专注小游戏验证、支付闭环和 H5 启动链路，随时都能开一局。"))
            .andExpect(jsonPath("$.data.walletBalanceFen").value(8600))
            .andExpect(jsonPath("$.data.stats[0].value").value("2"))
            .andExpect(jsonPath("$.data.stats[1].value").value("1"))
            .andExpect(jsonPath("$.data.stats[2].value").value("2"))
            .andExpect(jsonPath("$.data.recentGames[0].gameName").value("星际守望"))
            .andExpect(jsonPath("$.data.recentOrders[0].title").value("星际守望礼包"));
    }
}
