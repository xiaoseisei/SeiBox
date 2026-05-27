-- V6__add_review_fields.sql
-- 为 mini_game 增加审核字段，支持提交审核、通过和驳回

ALTER TABLE mini_game
    ADD COLUMN IF NOT EXISTS review_status TEXT NOT NULL DEFAULT 'pending_review',
    ADD COLUMN IF NOT EXISTS review_comment TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS reviewed_by TEXT NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_mini_game_review_status ON mini_game(review_status);

-- 兼容历史数据：已有游戏默认视为已通过审核
UPDATE mini_game
SET review_status = 'approved',
    review_comment = '',
    reviewed_at = COALESCE(reviewed_at, created_at),
    reviewed_by = CASE
        WHEN reviewed_by = '' THEN 'system'
        ELSE reviewed_by
    END
WHERE review_status = 'pending_review';
