-- payload_json 只需透传存储，无需 JSONB 的查询能力，
-- 改为 text 以保留 Flutter 客户端发送的原始 JSON 格式（key 顺序、空格等）
alter table mini_save_snapshot alter column payload_json type text;
