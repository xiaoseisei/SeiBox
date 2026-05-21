-- V1__init_schema.sql
-- 核心表: 用户、游戏、版本、文件对象
-- 覆盖 upload → download → launch 完整通路

-- ============================================
-- 用户
-- ============================================
CREATE TABLE IF NOT EXISTS mini_user (
    id                 BIGSERIAL PRIMARY KEY,
    username           TEXT NOT NULL UNIQUE,
    password           TEXT NOT NULL,              -- {noop} 前缀表示明文 (dev only)
    nickname           TEXT NOT NULL DEFAULT '',
    avatar_url         TEXT NOT NULL DEFAULT '',
    wallet_balance_fen BIGINT NOT NULL DEFAULT 0,  -- 钱包余额 (分)
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ============================================
-- 游戏
-- ============================================
CREATE TABLE IF NOT EXISTS mini_game (
    id              BIGSERIAL PRIMARY KEY,
    name            TEXT NOT NULL,
    description     TEXT NOT NULL DEFAULT '',
    developer_id    BIGINT REFERENCES mini_user(id),
    category        TEXT NOT NULL DEFAULT 'casual',
    icon_url        TEXT NOT NULL DEFAULT '',
    status          TEXT NOT NULL DEFAULT 'draft',  -- draft / published / archived
    install_count   BIGINT NOT NULL DEFAULT 0,
    latest_version  TEXT,                            -- 最新发布的版本号
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_game_status ON mini_game(status);
CREATE INDEX idx_game_category ON mini_game(category);

-- ============================================
-- 游戏版本
-- ============================================
CREATE TABLE IF NOT EXISTS mini_game_version (
    id               BIGSERIAL PRIMARY KEY,
    game_id          BIGINT NOT NULL REFERENCES mini_game(id),
    version          TEXT NOT NULL,                  -- 语义化版本: "1.0.0"
    file_path        TEXT NOT NULL,                  -- 存储路径 (objects/ 下)
    file_size_bytes  BIGINT NOT NULL,
    sha256           TEXT NOT NULL,
    changelog        TEXT NOT NULL DEFAULT '',
    force_update     BOOLEAN NOT NULL DEFAULT false,
    status           TEXT NOT NULL DEFAULT 'processing',  -- processing / ready / published
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (game_id, version)
);

CREATE INDEX idx_game_version_lookup ON mini_game_version(game_id, version);

-- ============================================
-- 文件对象 (SHA-256 内容寻址)
-- ============================================
CREATE TABLE IF NOT EXISTS mini_file_object (
    id              BIGSERIAL PRIMARY KEY,
    object_key      TEXT NOT NULL UNIQUE,    -- SHA-256 作为 key
    original_name   TEXT NOT NULL,
    size_bytes      BIGINT NOT NULL,
    sha256          TEXT NOT NULL,
    content_type    TEXT NOT NULL DEFAULT 'application/octet-stream',
    storage_path    TEXT NOT NULL,           -- 相对于 storage root 的路径
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_file_object_key ON mini_file_object(object_key);

-- ============================================
-- 游戏截图
-- ============================================
CREATE TABLE IF NOT EXISTS mini_game_screenshot (
    id          BIGSERIAL PRIMARY KEY,
    game_id     BIGINT NOT NULL REFERENCES mini_game(id),
    url         TEXT NOT NULL,
    sort_order  INT NOT NULL DEFAULT 0
);

-- ============================================
-- 游戏标签
-- ============================================
CREATE TABLE IF NOT EXISTS mini_game_tag (
    id          BIGSERIAL PRIMARY KEY,
    game_id     BIGINT NOT NULL REFERENCES mini_game(id),
    tag         TEXT NOT NULL,
    sort_order  INT NOT NULL DEFAULT 0
);
