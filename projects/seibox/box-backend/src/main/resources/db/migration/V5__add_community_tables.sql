-- V5__add_community_tables.sql
-- SeiBox community MVP: categories / posts / comments / likes / images

CREATE TABLE IF NOT EXISTS community_category (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(64) NOT NULL,
    slug          VARCHAR(64) NOT NULL UNIQUE,
    color         VARCHAR(7) NOT NULL DEFAULT '#63B85E',
    sort_order    INT NOT NULL DEFAULT 0,
    required_role VARCHAR(32) DEFAULT NULL,
    post_limit    INT NOT NULL DEFAULT 10,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS community_post (
    id              BIGSERIAL PRIMARY KEY,
    category_id     BIGINT NOT NULL REFERENCES community_category(id),
    author_id       BIGINT NOT NULL REFERENCES mini_user(id),
    title           VARCHAR(128) NOT NULL,
    content         TEXT NOT NULL,
    view_count      INT NOT NULL DEFAULT 0,
    like_count      INT NOT NULL DEFAULT 0,
    comment_count   INT NOT NULL DEFAULT 0,
    is_pinned       BOOLEAN NOT NULL DEFAULT false,
    is_essence      BOOLEAN NOT NULL DEFAULT false,
    hot_score       DOUBLE PRECISION NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_comment_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_community_post_category ON community_post(category_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_community_post_hot ON community_post(hot_score DESC);
CREATE INDEX IF NOT EXISTS idx_community_post_author ON community_post(author_id);

CREATE TABLE IF NOT EXISTS community_comment (
    id          BIGSERIAL PRIMARY KEY,
    post_id     BIGINT NOT NULL REFERENCES community_post(id) ON DELETE CASCADE,
    author_id   BIGINT NOT NULL REFERENCES mini_user(id),
    content     TEXT NOT NULL,
    like_count  INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_community_comment_post ON community_comment(post_id, created_at ASC);

CREATE TABLE IF NOT EXISTS community_like (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES mini_user(id),
    target_type VARCHAR(16) NOT NULL,
    target_id   BIGINT NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, target_type, target_id)
);

CREATE TABLE IF NOT EXISTS community_image (
    id            BIGSERIAL PRIMARY KEY,
    uploader_id   BIGINT NOT NULL REFERENCES mini_user(id),
    file_path     VARCHAR(512) NOT NULL,
    original_name VARCHAR(256),
    file_size     BIGINT NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO community_category (name, slug, color, sort_order, required_role, post_limit)
VALUES
    ('官方发布', 'official', '#D06A6A', 0, 'admin', 0),
    ('游戏攻略', 'guide', '#63B85E', 1, NULL, 5),
    ('闲聊灌水', 'chat', '#7ED8BF', 2, NULL, 10),
    ('BUG 反馈', 'bug', '#F0C97A', 3, NULL, 3),
    ('版本讨论', 'version', '#86B9FF', 4, NULL, 5)
ON CONFLICT (slug) DO NOTHING;
