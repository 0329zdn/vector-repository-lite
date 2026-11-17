-- ============================================================
-- SQLite 数据库结构
-- 该脚本在每次启动时执行；CREATE TABLE/INDEX IF NOT EXISTS 保证幂等，
-- 已存在的表不会被重复创建或覆盖。
-- ============================================================

-- ------------------------------------------------------------
-- 会话表
-- summary_cursor: 已经被压缩进摘要的历史消息数量（即下一条待压缩消息的索引）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_session
(
    session_id     TEXT PRIMARY KEY,
    title          TEXT    NOT NULL,
    summary_cursor INTEGER NOT NULL DEFAULT 0,
    create_time    INTEGER NOT NULL,
    update_time    INTEGER NOT NULL,
    CHECK (length(title) <= 100),
    CHECK (summary_cursor >= 0)
);

CREATE INDEX IF NOT EXISTS idx_chat_session_update_time
    ON chat_session (update_time DESC);

-- ------------------------------------------------------------
-- 历史消息表
-- 每条记录即一轮对话中的一条消息；id 自增，天然表示消息顺序
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_history
(
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id  TEXT    NOT NULL,
    role        TEXT    NOT NULL,
    content     TEXT    NOT NULL,
    status      TEXT    NOT NULL,
    create_time INTEGER NOT NULL,
    CHECK (role IN ('user', 'assistant')),
    CHECK (status IN ('completed', 'interrupted', 'error')),
    FOREIGN KEY (session_id) REFERENCES chat_session (session_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_chat_history_session
    ON chat_history (session_id, id);

-- ------------------------------------------------------------
-- 摘要表
-- start_index / end_index 为被压缩历史消息在会话中的下标（包含边界），
-- 覆盖的消息条数可由 end_index - start_index + 1 推算，无需单独存储
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS chat_summary
(
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id    TEXT    NOT NULL,
    content       TEXT    NOT NULL,
    start_index   INTEGER NOT NULL,
    end_index     INTEGER NOT NULL,
    create_time   INTEGER NOT NULL,
    CHECK (start_index >= 0),
    CHECK (end_index >= start_index),
    FOREIGN KEY (session_id) REFERENCES chat_session (session_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_chat_summary_session
    ON chat_summary (session_id, id);

-- ------------------------------------------------------------
-- Spring AI 对话记忆窗口表
-- 表名、列名与 Spring AI 官方 SQLite schema 保持一致
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS SPRING_AI_CHAT_MEMORY
(
    conversation_id TEXT    NOT NULL,
    content         TEXT    NOT NULL,
    type            TEXT    NOT NULL,
    timestamp       INTEGER NOT NULL,
    CHECK (type IN ('USER', 'ASSISTANT', 'SYSTEM', 'TOOL'))
);

CREATE INDEX IF NOT EXISTS SPRING_AI_CHAT_MEMORY_CONVERSATION_ID_TIMESTAMP_IDX
    ON SPRING_AI_CHAT_MEMORY (conversation_id, timestamp);

-- ------------------------------------------------------------
-- 知识库表
-- status: building(构建中) / ready(可用) / failed(构建失败，可重试)
-- 上传开始时先插入 building 记录，用主键唯一性代替分布式锁
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS knowledge_base
(
    knowledge_base_id TEXT PRIMARY KEY,
    status            TEXT    NOT NULL,
    create_time       INTEGER NOT NULL,
    update_time       INTEGER NOT NULL,
    CHECK (status IN ('building', 'ready', 'failed'))
);

CREATE INDEX IF NOT EXISTS idx_knowledge_base_status_time
    ON knowledge_base (status, create_time);

-- ------------------------------------------------------------
-- 知识库上传任务表
-- expire_at 用于定时清理历史任务
-- current_batch / total_batches 可由 processed_chunks / total_chunks
-- 与 batch_size 推算（向上取整），不单独建列
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS kb_upload_task
(
    task_id           TEXT PRIMARY KEY,
    knowledge_base_id TEXT    NOT NULL,
    file_name         TEXT    NOT NULL,
    status            TEXT    NOT NULL,
    message           TEXT,
    error_message     TEXT,
    total_chunks      INTEGER,
    processed_chunks  INTEGER,
    batch_size        INTEGER,
    start_time        INTEGER,
    finish_time       INTEGER,
    expire_at         INTEGER,
    CHECK (status IN ('pending', 'parsing', 'embedding', 'completed', 'failed')),
    FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base (knowledge_base_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_kb_upload_task_kb
    ON kb_upload_task (knowledge_base_id, start_time);

CREATE INDEX IF NOT EXISTS idx_kb_upload_task_expire
    ON kb_upload_task (expire_at);

-- ------------------------------------------------------------
-- 向量表
-- embedding 以 float32 小端字节序存入 BLOB；dimension 为向量维度
-- metadata 中的业务字段全部落列存储，不再另存 JSON 快照
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS kb_vector
(
    id                TEXT PRIMARY KEY,
    knowledge_base_id TEXT    NOT NULL,
    task_id           TEXT,
    file_name         TEXT,
    file_type         TEXT,
    chunk_index       INTEGER,
    page_number       INTEGER,
    slide_number      INTEGER,
    heading_path      TEXT,
    content           TEXT    NOT NULL,
    embedding         BLOB    NOT NULL,
    dimension         INTEGER NOT NULL,
    create_time       INTEGER NOT NULL,
    CHECK (dimension > 0),
    CHECK (length(embedding) = dimension * 4),
    FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base (knowledge_base_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_kb_vector_kb
    ON kb_vector (knowledge_base_id);

CREATE INDEX IF NOT EXISTS idx_kb_vector_task
    ON kb_vector (task_id);
