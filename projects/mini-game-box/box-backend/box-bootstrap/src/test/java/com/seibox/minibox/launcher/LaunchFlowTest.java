package com.seibox.minibox.launcher;

import static org.hamcrest.Matchers.containsString;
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
class LaunchFlowTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void prepareLaunchForPixelAdventureAndRoundTripSave() throws Exception {
        mockMvc.perform(post("/api/launcher/prepare")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":1}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.launchUrl", containsString("/h5/clicker-game/index.html")))
            .andExpect(jsonPath("$.data.sessionId").isString())
            .andExpect(jsonPath("$.data.startupMode").value("remote"));

        mockMvc.perform(post("/api/saves/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"saveVersion":1,"deviceId":"android-emulator","payload":"{\\"level\\":3,\\"coins\\":100}"}
                        """))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/saves/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.payload").value("{\"level\":3,\"coins\":100}"));
    }

    @Test
    void prepareLaunchForStarWatchUsesShopUrl() throws Exception {
        mockMvc.perform(post("/api/launcher/prepare")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":2}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.launchUrl", containsString("/h5/shop-game/index.html")))
            .andExpect(jsonPath("$.data.shellUrl", containsString("/h5/shop-game/index.html")))
            .andExpect(jsonPath("$.data.manifestUrl", containsString("/api/files/games/2/manifest")))
            .andExpect(jsonPath("$.data.entryMode").value("instant"))
            .andExpect(jsonPath("$.data.version").value("star-shell-1.0.0"));
    }

    @Test
    void rejectsStaleSaveVersion() throws Exception {
        mockMvc.perform(post("/api/saves/2")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"saveVersion":2,"deviceId":"device-a","payload":"{\\"level\\":5}"}
                        """))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/saves/2")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"saveVersion":1,"deviceId":"device-b","payload":"{\\"level\\":3}"}
                        """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("SAVE_VERSION_CONFLICT"));
    }
}
