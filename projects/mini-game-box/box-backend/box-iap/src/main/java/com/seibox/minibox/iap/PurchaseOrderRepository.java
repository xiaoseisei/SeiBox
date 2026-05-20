package com.seibox.minibox.iap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PurchaseOrderRepository {

    private final JdbcTemplate jdbcTemplate;

    public PurchaseOrderRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Object[] findByOrderNo(Long userId, String orderNo) {
        var list = jdbcTemplate.query(
            "select status, amount_fen from mini_purchase_order where user_id = ? and order_no = ?",
            (rs, rn) -> new Object[]{rs.getString("status"), rs.getInt("amount_fen")},
            userId,
            orderNo
        );
        return list.isEmpty() ? null : list.getFirst();
    }

    public void createOrder(String orderNo, Long userId, Long gameId, String skuCode, String skuName, int amountFen, String status) {
        jdbcTemplate.update(
            """
            insert into mini_purchase_order
                (order_no, user_id, game_id, sku_code, sku_name, amount_fen, status)
            values (?, ?, ?, ?, ?, ?, ?)
            """,
            orderNo,
            userId,
            gameId,
            skuCode,
            skuName,
            amountFen,
            status
        );
    }

    public void markPaid(Long userId, String orderNo) {
        jdbcTemplate.update(
            "update mini_purchase_order set status = 'PAID', paid_at = now(), updated_at = now() where user_id = ? and order_no = ?",
            userId,
            orderNo
        );
    }
}
