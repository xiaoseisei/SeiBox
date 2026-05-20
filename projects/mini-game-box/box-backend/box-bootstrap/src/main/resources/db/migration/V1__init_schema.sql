create extension if not exists pgcrypto;

create table if not exists mini_user (
    id bigserial primary key,
    username varchar(64) not null unique,
    password_hash varchar(128) not null,
    nickname varchar(64) not null,
    avatar_url varchar(256) not null,
    bio text not null default '',
    wallet_balance_fen integer not null default 0,
    status varchar(32) not null default 'ACTIVE',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists mini_game (
    id bigserial primary key,
    code varchar(64) not null unique,
    name varchar(128) not null,
    description text not null,
    cover_url varchar(256) not null default '',
    startup_style varchar(32) not null,
    shell_url varchar(512) not null default '',
    manifest_url varchar(512) not null default '',
    launch_url varchar(512) not null default '',
    score numeric(4, 2) not null default 0,
    supports_instant_launch boolean not null default true,
    status varchar(32) not null default 'PUBLISHED',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists mini_game_tag (
    id bigserial primary key,
    game_id bigint not null references mini_game(id) on delete cascade,
    tag varchar(64) not null,
    sort_order integer not null default 0
);

create table if not exists mini_game_screenshot (
    id bigserial primary key,
    game_id bigint not null references mini_game(id) on delete cascade,
    image_url varchar(512) not null,
    sort_order integer not null default 0
);

create table if not exists mini_launch_session (
    id bigserial primary key,
    session_id varchar(64) not null unique,
    user_id bigint not null references mini_user(id),
    game_id bigint not null references mini_game(id),
    launch_url varchar(512) not null,
    shell_url varchar(512) not null,
    manifest_url varchar(512) not null,
    entry_mode varchar(32) not null,
    startup_mode varchar(32) not null,
    cache_policy varchar(32) not null,
    main_package_version varchar(64) not null default '',
    main_package_hash varchar(128) not null default '',
    resource_json jsonb not null default '{}'::jsonb,
    preload_assets_json jsonb not null default '[]'::jsonb,
    status varchar(32) not null default 'CREATED',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists mini_save_snapshot (
    id bigserial primary key,
    game_id bigint not null references mini_game(id),
    user_id bigint not null references mini_user(id),
    device_id varchar(128) not null,
    save_version integer not null,
    payload_json jsonb not null,
    conflict_result varchar(32) not null default 'NONE',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (game_id, user_id, device_id, save_version)
);

create table if not exists mini_purchase_order (
    id bigserial primary key,
    order_no varchar(64) not null unique,
    user_id bigint not null references mini_user(id),
    game_id bigint references mini_game(id),
    sku_code varchar(64) not null,
    sku_name varchar(128) not null,
    amount_fen integer not null,
    status varchar(32) not null,
    created_at timestamptz not null default now(),
    paid_at timestamptz,
    updated_at timestamptz not null default now()
);

create table if not exists mini_payment_record (
    id bigserial primary key,
    order_no varchar(64) not null references mini_purchase_order(order_no) on delete cascade,
    channel varchar(32) not null,
    external_txn_id varchar(128) not null default '',
    payment_status varchar(32) not null,
    amount_fen integer not null,
    raw_payload_json jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);

create table if not exists mini_wallet_ledger (
    id bigserial primary key,
    user_id bigint not null references mini_user(id),
    order_no varchar(64),
    biz_type varchar(32) not null,
    change_fen integer not null,
    balance_after_fen integer not null,
    remark varchar(256) not null default '',
    created_at timestamptz not null default now()
);

create table if not exists mini_community_post (
    id bigserial primary key,
    user_id bigint not null references mini_user(id),
    game_id bigint references mini_game(id),
    title varchar(200) not null,
    content text not null,
    cover_url varchar(512) not null default '',
    status varchar(32) not null default 'PUBLISHED',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists mini_community_comment (
    id bigserial primary key,
    post_id bigint not null references mini_community_post(id) on delete cascade,
    user_id bigint not null references mini_user(id),
    content text not null,
    created_at timestamptz not null default now()
);

create table if not exists mini_file_object (
    id bigserial primary key,
    object_key varchar(256) not null unique,
    file_name varchar(256) not null,
    content_type varchar(128) not null,
    storage_type varchar(32) not null,
    object_url varchar(512) not null,
    size_bytes bigint not null default 0,
    checksum varchar(128) not null default '',
    metadata_json jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);
