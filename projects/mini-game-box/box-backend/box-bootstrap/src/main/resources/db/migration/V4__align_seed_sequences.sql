select setval(pg_get_serial_sequence('mini_user', 'id'), coalesce((select max(id) from mini_user), 1), true);
select setval(pg_get_serial_sequence('mini_game', 'id'), coalesce((select max(id) from mini_game), 1), true);
select setval(pg_get_serial_sequence('mini_community_post', 'id'), coalesce((select max(id) from mini_community_post), 1), true);
