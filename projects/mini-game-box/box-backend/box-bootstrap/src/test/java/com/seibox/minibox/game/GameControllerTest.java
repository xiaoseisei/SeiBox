package com.seibox.minibox.game;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class GameControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listGamesReturnsSections() throws Exception {
        mockMvc.perform(get("/api/games/home"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.sections[0].title").value("自制小游戏"))
            .andExpect(jsonPath("$.data.sections[0].games[0].name").value("像素冒险"))
            .andExpect(jsonPath("$.data.sections[0].games[1].name").value("星际守望"));
    }
}
