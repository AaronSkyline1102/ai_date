-- 可选的一次性优化，适用于 H2 (MySQL mode) 和 MySQL。
-- 此文件不会随应用启动自动执行。请先确认索引不存在，再手动执行一次。
-- 不使用 CREATE INDEX IF NOT EXISTS，因为 MySQL 不支持该语法。
-- 索引加速按 session_id 查询、按 id 排序的历史和完整导出。
CREATE INDEX idx_chat_message_session_id ON t_chat_message (session_id, id);
