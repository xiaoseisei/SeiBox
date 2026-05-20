package com.seibox.minibox.iap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PurchaseOrderRepository {

    private final JdbcTemplate jdbcTemplate;

    public PurchaseOrderRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 查询订单状态和金额，返回 Object[]{status, amountFen}，无记录时返回 null */
    public Object[] findByOrderNo(String orderNo) {
        var list = jdbcTemplate.query(
            "select status, amount_fen from mini_purchase_order where order_no = ?",
            (rs, rn) -> new Object[]{ rs.getString("status"), rs.getInt("amount_fen") },
            orderNo);
        return list.isEmpty() ? null : list.getFirst();
    }

    /** 创建订单，默认使用 demo 用户 (user_id=1) */
    public void createOrder(String orderNo, Long gameId, String skuCode, String skuName, int amountFen, String status) {
        jdbcTemplate.update("""
            insert into mini_purchase_order
                (order_no, user_id, game_id, sku_code, sku_name, amount_fen, status)
            values (?, 1, ?, ?, ?, ?, ?)
            """, orderNo, gameId, skuCode, skuName, amountFen, status);
    }

    /** 更新订单为已支付 */
    public void markPaid(String orderNo) {
        jdbcTemplate.update(
            "update mini_purchase_order set status = 'PAID', paid_at = now(), updated_at = now() where order_no = ?",
            orderNo);
    }
}
