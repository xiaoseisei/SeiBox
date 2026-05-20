package com.seibox.minibox.iap;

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
class IapControllerTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createPurchaseOrderReturnsOrderNumber() throws Exception {
        mockMvc.perform(post("/api/iap/order")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":1,"skuId":"coin_pack_6"}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.orderNo").isString());
    }

    @Test
    void duplicatePayDoesNotChargeTwice() throws Exception {
        mockMvc.perform(post("/api/iap/order/ORDER-1/pay"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/iap/order/ORDER-1/pay"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("ORDER_ALREADY_PAID"));
    }
}
