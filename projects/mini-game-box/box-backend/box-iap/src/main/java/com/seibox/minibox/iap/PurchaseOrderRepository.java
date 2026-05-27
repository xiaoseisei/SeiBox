package com.seibox.minibox.iap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class PurchaseOrderRepository {

    private static final RowMapper<PurchaseOrder> ORDER_ROW_MAPPER = (rs, rowNum) -> new PurchaseOrder(
        rs.getString("order_no"),
        rs.getLong("user_id"),
        rs.getObject("game_id", Long.class),
        rs.getString("sku_code"),
        rs.getString("sku_name"),
        rs.getInt("amount_fen"),
        rs.getString("status")
    );

    private final JdbcTemplate jdbcTemplate;

    public PurchaseOrderRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PurchaseOrder findByOrderNo(Long userId, String orderNo) {
        var list = jdbcTemplate.query(
            """
            select order_no, user_id, game_id, sku_code, sku_name, amount_fen, status
            from mini_purchase_order
            where user_id = ? and order_no = ?
            """,
            ORDER_ROW_MAPPER,
            userId,
            orderNo
        );
        return list.isEmpty() ? null : list.getFirst();
    }

    public PurchaseOrder findByOrderNoForUpdate(Long userId, String orderNo) {
        var list = jdbcTemplate.query(
            """
            select order_no, user_id, game_id, sku_code, sku_name, amount_fen, status
            from mini_purchase_order
            where user_id = ? and order_no = ?
            for update
            """,
            ORDER_ROW_MAPPER,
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

    public void createOrderIfAbsent(String orderNo, Long userId, Long gameId, String skuCode, String skuName, int amountFen, String status) {
        jdbcTemplate.update(
            """
            insert into mini_purchase_order
                (order_no, user_id, game_id, sku_code, sku_name, amount_fen, status)
            values (?, ?, ?, ?, ?, ?, ?)
            on conflict (order_no) do nothing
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
            """
            update mini_purchase_order
            set status = 'PAID', paid_at = now(), updated_at = now()
            where user_id = ? and order_no = ?
            """,
            userId,
            orderNo
        );
    }

    public record PurchaseOrder(
        String orderNo,
        Long userId,
        Long gameId,
        String skuCode,
        String skuName,
        int amountFen,
        String status
    ) {
    }
}
