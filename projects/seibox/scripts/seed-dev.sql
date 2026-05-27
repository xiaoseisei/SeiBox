-- scripts/seed-dev.sql
-- 开发演示种子: 本地启动后手工验证 upload / resolve / package 全链路所需的数据
-- 执行方式: docker compose exec -T postgres psql -U seibox -d seibox < scripts/seed-dev.sql

-- 种子开发者: 密码 dev123（{noop} 格式，首次登录时会自动升级为 BCrypt）
INSERT INTO mini_user (id, username, password, nickname, wallet_balance_fen, role)
VALUES (1, 'dev', '{noop}dev123', '开发者Sei', 100000, 'developer')
ON CONFLICT (id) DO NOTHING;

-- 超级管理员: xiaosei，用于后续所有功能测试
-- 密码 xiaosei123（{noop} 格式，首次登录自动升级为 BCrypt）
INSERT INTO mini_user (id, username, password, nickname, role)
VALUES (2, 'xiaosei', '{noop}xiaosei123', '超级管理员', 'admin')
ON CONFLICT (id) DO NOTHING;

-- 开发者档案
INSERT INTO mini_developer_profile (user_id, organization_name, contact_email)
VALUES (1, 'SeiBox Studio', 'dev@seibox.com')
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO mini_game (id, name, description, developer_id, category, icon_url, status, latest_version)
VALUES (1, '像素冒险', '一款点击冒险小游戏', 1, 'casual', '/h5/clicker-game/icon.png', 'published', '1.0.0')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mini_game (id, name, description, developer_id, category, icon_url, status, latest_version)
VALUES (2, '太空冲刺', '一款节奏更快的街机跑酷小游戏', 1, 'arcade', '/h5/space-run/icon.png', 'draft', NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO mini_game_tag (game_id, tag) VALUES (1, '休闲'), (1, '像素'), (1, '点击')
ON CONFLICT DO NOTHING;

INSERT INTO mini_game_tag (game_id, tag) VALUES (2, '街机'), (2, '跑酷'), (2, '科幻')
ON CONFLICT DO NOTHING;

-- 修复序列：同步手动插入的 id，防止后续 INSERT 时主键冲突
SELECT setval('mini_user_id_seq', (SELECT MAX(id) FROM mini_user));
SELECT setval('mini_game_id_seq', (SELECT MAX(id) FROM mini_game));
