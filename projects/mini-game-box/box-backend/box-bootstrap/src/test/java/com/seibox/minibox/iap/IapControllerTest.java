package com.seibox.minibox.iap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.seibox.minibox.EmbeddedPostgresTestSupport;
import com.seibox.minibox.MiniBoxSpringBootTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@MiniBoxSpringBootTest
@AutoConfigureMockMvc
class IapControllerTest extends EmbeddedPostgresTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void resetWalletAndTestOrders() {
        jdbcTemplate.update("delete from mini_wallet_ledger where order_no = 'ORDER-1' or order_no like 'IAP-%'");
        jdbcTemplate.update("delete from mini_purchase_order where order_no = 'ORDER-1' or order_no like 'IAP-%'");
        jdbcTemplate.update("update mini_user set wallet_balance_fen = 8600 where id = 1");
    }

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
    void createPurchaseOrderReturnsOrderNumber() throws Exception {
        String token = loginAndGetToken();

        mockMvc.perform(post("/api/iap/order")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":1,"skuId":"coin_pack_6"}
                        """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.orderNo").isString())
            .andExpect(jsonPath("$.data.status").value("CREATED"))
            .andExpect(jsonPath("$.data.amountFen").value(600));
    }

    @Test
    void payShouldDeductWalletBalanceAndCreateLedgerEntry() throws Exception {
        String token = loginAndGetToken();

        String createOrderResponse = mockMvc.perform(post("/api/iap/order")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":1,"skuId":"coin_pack_6"}
                        """))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String orderNo = extractValue(createOrderResponse, "orderNo");

        mockMvc.perform(post("/api/iap/order/{orderNo}/pay", orderNo)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.orderNo").value(orderNo))
            .andExpect(jsonPath("$.data.status").value("PAID"))
            .andExpect(jsonPath("$.data.amountFen").value(600));

        Integer walletBalanceFen = jdbcTemplate.queryForObject(
            "select wallet_balance_fen from mini_user where id = 1",
            Integer.class
        );
        assertThat(walletBalanceFen).isEqualTo(8000);

        Integer ledgerCount = jdbcTemplate.queryForObject(
            "select count(*) from mini_wallet_ledger where user_id = 1 and order_no = ? and biz_type = 'IAP_PAY'",
            Integer.class,
            orderNo
        );
        assertThat(ledgerCount).isEqualTo(1);

        Integer changeFen = jdbcTemplate.queryForObject(
            "select change_fen from mini_wallet_ledger where user_id = 1 and order_no = ?",
            Integer.class,
            orderNo
        );
        Integer balanceAfterFen = jdbcTemplate.queryForObject(
            "select balance_after_fen from mini_wallet_ledger where user_id = 1 and order_no = ?",
            Integer.class,
            orderNo
        );
        String orderStatus = jdbcTemplate.queryForObject(
            "select status from mini_purchase_order where order_no = ?",
            String.class,
            orderNo
        );

        assertThat(changeFen).isEqualTo(-600);
        assertThat(balanceAfterFen).isEqualTo(8000);
        assertThat(orderStatus).isEqualTo("PAID");
    }

    @Test
    void duplicatePayDoesNotChargeTwice() throws Exception {
        String token = loginAndGetToken();

        mockMvc.perform(post("/api/iap/order/ORDER-1/pay")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/iap/order/ORDER-1/pay")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("ORDER_ALREADY_PAID"));

        Integer walletBalanceFen = jdbcTemplate.queryForObject(
            "select wallet_balance_fen from mini_user where id = 1",
            Integer.class
        );
        Integer ledgerCount = jdbcTemplate.queryForObject(
            "select count(*) from mini_wallet_ledger where user_id = 1 and order_no = 'ORDER-1'",
            Integer.class
        );

        assertThat(walletBalanceFen).isEqualTo(8000);
        assertThat(ledgerCount).isEqualTo(1);
    }

    @Test
    void insufficientBalanceShouldKeepOrderUnpaid() throws Exception {
        String token = loginAndGetToken();

        String createOrderResponse = mockMvc.perform(post("/api/iap/order")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":1,"skuId":"coin_pack_6"}
                        """))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String orderNo = extractValue(createOrderResponse, "orderNo");
        jdbcTemplate.update("update mini_user set wallet_balance_fen = 500 where id = 1");

        mockMvc.perform(post("/api/iap/order/{orderNo}/pay", orderNo)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error.code").value("INSUFFICIENT_WALLET_BALANCE"));

        String orderStatus = jdbcTemplate.queryForObject(
            "select status from mini_purchase_order where order_no = ?",
            String.class,
            orderNo
        );
        Integer ledgerCount = jdbcTemplate.queryForObject(
            "select count(*) from mini_wallet_ledger where order_no = ?",
            Integer.class,
            orderNo
        );
        Integer walletBalanceFen = jdbcTemplate.queryForObject(
            "select wallet_balance_fen from mini_user where id = 1",
            Integer.class
        );

        assertThat(orderStatus).isEqualTo("CREATED");
        assertThat(ledgerCount).isEqualTo(0);
        assertThat(walletBalanceFen).isEqualTo(500);
    }

    @Test
    void iapEndpointsRequireBearerToken() throws Exception {
        mockMvc.perform(post("/api/iap/order")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"gameId":1,"skuId":"coin_pack_6"}
                        """))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/iap/order/ORDER-1/pay"))
            .andExpect(status().isUnauthorized());
    }

    private String extractValue(String json, String key) {
        String marker = "\"" + key + "\":\"";
        int start = json.indexOf(marker);
        int valueStart = start + marker.length();
        int valueEnd = json.indexOf('"', valueStart);
        return json.substring(valueStart, valueEnd);
    }
}
