-- V3__add_auth_tables.sql
-- JWT 鉴权体系：用户角色、Refresh Token 存储、开发者档案

-- ============================================
-- 1. 用户角色扩展
-- ============================================
ALTER TABLE mini_user
    ADD COLUMN IF NOT EXISTS role TEXT NOT NULL DEFAULT 'user';

COMMENT ON COLUMN mini_user.role IS '用户角色: user / developer / admin';

-- ============================================
-- 2. Refresh Token 存储（支持轮换与撤销检测）
-- ============================================
CREATE TABLE IF NOT EXISTS mini_refresh_token (
    id               BIGSERIAL PRIMARY KEY,
    token_hash       TEXT NOT NULL UNIQUE,
    user_id          BIGINT NOT NULL REFERENCES mini_user(id),
    device_info      TEXT NOT NULL DEFAULT '',
    issued_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ NOT NULL,
    revoked_at       TIMESTAMPTZ,
    replaced_by_hash TEXT
);

CREATE INDEX IF NOT EXISTS idx_refresh_token_user ON mini_refresh_token(user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_token_hash ON mini_refresh_token(token_hash);

-- ============================================
-- 3. 开发者档案（叠加在用户账号之上）
-- ============================================
CREATE TABLE IF NOT EXISTS mini_developer_profile (
    user_id           BIGINT PRIMARY KEY REFERENCES mini_user(id),
    organization_name TEXT NOT NULL DEFAULT '',
    contact_email     TEXT NOT NULL DEFAULT '',
    status            TEXT NOT NULL DEFAULT 'approved',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
