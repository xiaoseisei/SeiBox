-- src/test/resources/sql/test-data.sql
-- 测试种子: 仅用于自动化测试，不污染运行环境

INSERT INTO mini_user (id, username, password, nickname, wallet_balance_fen)
VALUES (1, 'test_dev', '{noop}test123', '测试开发者', 100000);

INSERT INTO mini_game (id, name, description, developer_id, category, icon_url, status, latest_version)
VALUES (1, '测试游戏', '用于测试上传和启动流程的游戏', 1, 'casual', '', 'published', '1.0.0');

INSERT INTO mini_game_tag (game_id, tag) VALUES (1, '测试'), (1, '休闲');

INSERT INTO mini_game_version (game_id, version, file_path, file_size_bytes, sha256, changelog, force_update, status)
VALUES (1, '1.0.0', 'objects/ab/abc123...', 1024, 'abc123...', '初始版本', false, 'ready');
