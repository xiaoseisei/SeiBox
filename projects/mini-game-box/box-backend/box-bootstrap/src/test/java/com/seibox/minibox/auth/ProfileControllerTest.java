package com.seibox.minibox.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seibox.minibox.EmbeddedPostgresTestSupport;
import com.seibox.minibox.MiniBoxSpringBootTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@MiniBoxSpringBootTest
@AutoConfigureMockMvc
class ProfileControllerTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void meReturnsProfileSnapshot() throws Exception {
        mockMvc.perform(get("/api/profile/me"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nickname").value("SeiBox Player"))
            .andExpect(jsonPath("$.data.stats[0].label").value("游戏数"));
    }
}
