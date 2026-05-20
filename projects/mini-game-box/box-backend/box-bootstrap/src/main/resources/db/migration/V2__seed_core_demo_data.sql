insert into mini_user (id, username, password_hash, nickname, avatar_url, bio, wallet_balance_fen, status)
values
    (1, 'demo', '{noop}123456', 'SeiBox Player', '/static/avatars/demo.png',
     '专注小游戏验证、支付闭环和 H5 启动链路，随时都能开一局。', 8600, 'ACTIVE')
on conflict (id) do update
set username = excluded.username,
    password_hash = excluded.password_hash,
    nickname = excluded.nickname,
    avatar_url = excluded.avatar_url,
    bio = excluded.bio,
    wallet_balance_fen = excluded.wallet_balance_fen,
    status = excluded.status;

insert into mini_game (id, code, name, description, cover_url, startup_style, shell_url, manifest_url, launch_url, score, supports_instant_launch, status)
values
    (1, 'pixel-adventure', '像素冒险', '点击收集金币、升级关卡并验证存档与分享闭环的像素风 H5 游戏。', '', 'instant',
     'http://127.0.0.1:8080/h5/clicker-game/index.html',
     'http://127.0.0.1:8080/api/files/games/1/manifest',
     'http://127.0.0.1:8080/h5/clicker-game/index.html',
     9.4, true, 'PUBLISHED'),
    (2, 'galaxy-watch', '星际守望', '验证支付、发货、背包与存档恢复的星际题材 H5 游戏。', '', 'instant',
     'http://127.0.0.1:8080/h5/shop-game/index.html',
     'http://127.0.0.1:8080/api/files/games/2/manifest',
     'http://127.0.0.1:8080/h5/shop-game/index.html',
     9.1, true, 'PUBLISHED')
on conflict (id) do update
set code = excluded.code,
    name = excluded.name,
    description = excluded.description,
    cover_url = excluded.cover_url,
    startup_style = excluded.startup_style,
    shell_url = excluded.shell_url,
    manifest_url = excluded.manifest_url,
    launch_url = excluded.launch_url,
    score = excluded.score,
    supports_instant_launch = excluded.supports_instant_launch,
    status = excluded.status;

insert into mini_game_tag (game_id, tag, sort_order)
values
    (1, '像素', 0),
    (1, '点击', 1),
    (1, '存档', 2),
    (1, '分享', 3),
    (2, '内购', 0),
    (2, '背包', 1),
    (2, '支付', 2),
    (2, '发货', 3)
on conflict do nothing;

insert into mini_game_screenshot (game_id, image_url, sort_order)
values
    (1, '/h5/clicker-game/screenshots/cover-1.png', 0),
    (1, '/h5/clicker-game/screenshots/cover-2.png', 1),
    (2, '/h5/shop-game/screenshots/cover-1.png', 0),
    (2, '/h5/shop-game/screenshots/cover-2.png', 1)
on conflict do nothing;
