-- scripts/seed-dev.sql
-- 开发演示种子: 本地启动后手工验证 upload / resolve / package 全链路所需的数据
-- 执行方式: docker compose exec -T postgres psql -U seibox -d seibox < scripts/seed-dev.sql

INSERT INTO mini_user (id, username, password, nickname, wallet_balance_fen)
VALUES (1, 'dev', '{noop}dev123', '开发者Sei', 100000)
ON CONFLICT (id) DO NOTHING;

INSERT INTO mini_game (id, name, description, developer_id, category, icon_url, status, latest_version)
VALUES (1, '像素冒险', '一款点击冒险小游戏', 1, 'casual', '/h5/clicker-game/icon.png', 'published', '1.0.0')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mini_game_tag (game_id, tag) VALUES (1, '休闲'), (1, '像素'), (1, '点击')
ON CONFLICT DO NOTHING;
