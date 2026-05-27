-- V2__add_manifest_columns.sql
-- 为 game_version 添加 manifest 摘要字段，解耦版本记录与 zip 包。

ALTER TABLE mini_game_version
    ADD COLUMN IF NOT EXISTS manifest_name TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS entry_file TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS asset_count INT NOT NULL DEFAULT 0;
