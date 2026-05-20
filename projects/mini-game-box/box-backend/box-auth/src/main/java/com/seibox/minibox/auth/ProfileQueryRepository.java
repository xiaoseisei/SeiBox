package com.seibox.minibox.auth;

import com.seibox.minibox.auth.ProfileResponse.RecentGame;
import com.seibox.minibox.auth.ProfileResponse.RecentOrder;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileQueryRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public ProfileQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    public ProfileSnapshot loadSnapshot(Long userId) {
        Integer gamesCount = jdbcTemplate.queryForObject(
            """
                select count(distinct game_id)
                from mini_launch_session
                where user_id = :userId and game_id is not null
                """,
            new MapSqlParameterSource("userId", userId),
            Integer.class
        );
        Integer savesCount = jdbcTemplate.queryForObject(
            """
                select count(*)
                from mini_save_snapshot
                where user_id = :userId
                """,
            new MapSqlParameterSource("userId", userId),
            Integer.class
        );
        Integer ordersCount = jdbcTemplate.queryForObject(
            """
                select count(*)
                from mini_purchase_order
                where user_id = :userId
                """,
            new MapSqlParameterSource("userId", userId),
            Integer.class
        );

        List<RecentGame> recentGames = jdbcTemplate.query(
            """
                select g.id as game_id, g.name as game_name, to_char(ls.created_at, 'YYYY-MM-DD HH24:MI') as last_played_at
                from mini_launch_session ls
                join mini_game g on g.id = ls.game_id
                where ls.user_id = :userId
                order by ls.created_at desc, ls.id desc
                limit 5
                """,
            new MapSqlParameterSource("userId", userId),
            (rs, rowNum) -> new RecentGame(
                rs.getLong("game_id"),
                rs.getString("game_name"),
                rs.getString("last_played_at")
            )
        );

        List<RecentOrder> recentOrders = jdbcTemplate.query(
            """
                select po.order_no, po.sku_name, po.status, po.amount_fen
                from mini_purchase_order po
                where po.user_id = :userId
                order by po.created_at desc, po.id desc
                limit 5
                """,
            new MapSqlParameterSource("userId", userId),
            (rs, rowNum) -> new RecentOrder(
                rs.getString("order_no"),
                rs.getString("sku_name"),
                rs.getString("status"),
                rs.getInt("amount_fen")
            )
        );

        return new ProfileSnapshot(
            gamesCount == null ? 0 : gamesCount,
            savesCount == null ? 0 : savesCount,
            ordersCount == null ? 0 : ordersCount,
            recentGames,
            recentOrders
        );
    }

    public record ProfileSnapshot(
        int gamesCount,
        int savesCount,
        int ordersCount,
        List<RecentGame> recentGames,
        List<RecentOrder> recentOrders
    ) {
    }
}
