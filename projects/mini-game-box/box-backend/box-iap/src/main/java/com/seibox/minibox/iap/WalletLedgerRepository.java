package com.seibox.minibox.iap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class WalletLedgerRepository {

    private final JdbcTemplate jdbcTemplate;

    public WalletLedgerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Integer lockWalletBalance(Long userId) {
        var list = jdbcTemplate.query(
            "select wallet_balance_fen from mini_user where id = ? for update",
            (rs, rowNum) -> rs.getInt("wallet_balance_fen"),
            userId
        );
        return list.isEmpty() ? null : list.getFirst();
    }

    public void updateWalletBalance(Long userId, int walletBalanceFen) {
        jdbcTemplate.update(
            "update mini_user set wallet_balance_fen = ?, updated_at = now() where id = ?",
            walletBalanceFen,
            userId
        );
    }

    public void createLedgerEntry(
        Long userId,
        String orderNo,
        String bizType,
        int changeFen,
        int balanceAfterFen,
        String remark
    ) {
        jdbcTemplate.update(
            """
            insert into mini_wallet_ledger
                (user_id, order_no, biz_type, change_fen, balance_after_fen, remark)
            values (?, ?, ?, ?, ?, ?)
            """,
            userId,
            orderNo,
            bizType,
            changeFen,
            balanceAfterFen,
            remark
        );
    }
}
