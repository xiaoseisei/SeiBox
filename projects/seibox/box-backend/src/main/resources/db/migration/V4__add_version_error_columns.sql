-- V4__add_version_error_columns.sql
-- 为上传最终一致性优化：失败可定位、残留可清理。
-- processing → ready 状态机中，失败的版本保留错误信息供前端排查。

ALTER TABLE mini_game_version
    ADD COLUMN IF NOT EXISTS error_code    TEXT,
    ADD COLUMN IF NOT EXISTS error_message TEXT,
    ADD COLUMN IF NOT EXISTS failed_at     TIMESTAMPTZ;

COMMENT ON COLUMN mini_game_version.error_code IS '失败错误码，如 PUBLISH_FAILED / INTEGRITY_CHECK_FAILED';
COMMENT ON COLUMN mini_game_version.error_message IS '失败描述信息';
COMMENT ON COLUMN mini_game_version.failed_at IS '失败时间戳';
