insert into mini_launch_session (
    session_id, user_id, game_id, launch_url, shell_url, manifest_url,
    entry_mode, startup_mode, cache_policy, main_package_version,
    main_package_hash, resource_json, preload_assets_json, status, created_at, updated_at
)
values
    ('launch-demo-1', 1, 1, 'http://127.0.0.1:8080/h5/clicker-game/index.html',
     'http://127.0.0.1:8080/h5/clicker-game/index.html',
     'http://127.0.0.1:8080/api/files/games/1/manifest',
     'shell', 'remote', 'online', '1.0.0', '', '{}'::jsonb, '[]'::jsonb, 'COMPLETED',
     '2026-05-18 19:20:00+08'::timestamptz, '2026-05-18 19:20:00+08'::timestamptz),
    ('launch-demo-2', 1, 2, 'http://127.0.0.1:8080/h5/shop-game/index.html',
     'http://127.0.0.1:8080/h5/shop-game/index.html',
     'http://127.0.0.1:8080/api/files/games/2/manifest',
     'shell', 'remote', 'online', '1.0.0', '', '{}'::jsonb, '[]'::jsonb, 'COMPLETED',
     '2026-05-18 20:05:00+08'::timestamptz, '2026-05-18 20:05:00+08'::timestamptz)
on conflict (session_id) do nothing;

insert into mini_save_snapshot (
    game_id, user_id, device_id, save_version, payload_json, conflict_result, created_at, updated_at
)
values
    (1, 1, 'demo-device', 1, '{"coins":120,"level":3}'::jsonb, 'NONE',
     '2026-05-18 19:30:00+08'::timestamptz, '2026-05-18 19:30:00+08'::timestamptz)
on conflict (game_id, user_id, device_id, save_version) do nothing;

insert into mini_purchase_order (
    order_no, user_id, game_id, sku_code, sku_name, amount_fen, status, created_at, paid_at, updated_at
)
values
    ('IAP-20260518-0001', 1, 2, 'starter-pack', '星际守望礼包', 600, 'PAID',
     '2026-05-18 20:30:00+08'::timestamptz, '2026-05-18 20:31:00+08'::timestamptz, '2026-05-18 20:31:00+08'::timestamptz),
    ('IAP-20260518-0002', 1, 1, 'energy-pack', '像素冒险体力包', 300, 'CREATED',
     '2026-05-18 20:20:00+08'::timestamptz, null, '2026-05-18 20:20:00+08'::timestamptz)
on conflict (order_no) do nothing;
