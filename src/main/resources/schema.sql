-- 课程表
CREATE TABLE IF NOT EXISTS t_course (
                                        id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                                        user_id      VARCHAR(64)  NOT NULL COMMENT '用户ID',
    course_name  VARCHAR(128) NOT NULL COMMENT '课程名称',
    teacher      VARCHAR(64)           COMMENT '任课老师',
    location     VARCHAR(128)          COMMENT '上课地点',
    day_of_week  INT          NOT NULL COMMENT '星期几：1=周一 ... 7=周日',
    start_time   VARCHAR(8)   NOT NULL COMMENT '开始时间 HH:mm',
    end_time     VARCHAR(8)   NOT NULL COMMENT '结束时间 HH:mm',
    weeks        VARCHAR(64)           COMMENT '周次描述，如 1-16 周',
    created_at   DATETIME              COMMENT '创建时间',
    PRIMARY KEY (id)
    );

-- 待办表
CREATE TABLE IF NOT EXISTS t_todo (
                                      id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
                                      user_id     VARCHAR(64)  NOT NULL COMMENT '用户ID',
    title       VARCHAR(255) NOT NULL COMMENT '待办标题',
    content     TEXT                  COMMENT '详细内容',
    due_time    DATETIME              COMMENT '截止时间',
    priority    INT          DEFAULT 2 COMMENT '优先级：1高 2中 3低',
    status      INT          DEFAULT 0 COMMENT '状态：0未完成 1已完成',
    tags        VARCHAR(128)          COMMENT '标签，逗号分隔',
    created_at  DATETIME              COMMENT '创建时间',
    updated_at  DATETIME              COMMENT '更新时间',
    PRIMARY KEY (id)
    );

-- 聊天记录表（多轮对话记忆）
CREATE TABLE IF NOT EXISTS t_chat_message (
                                              id           BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
                                              session_id   VARCHAR(64) NOT NULL COMMENT '会话ID',
    role         VARCHAR(16) NOT NULL COMMENT '角色：user/assistant/tool',
    content      TEXT                 COMMENT '消息内容',
    tool_name    VARCHAR(64)          COMMENT '工具名（role=tool 时有值）',
    created_at   DATETIME             COMMENT '创建时间',
    PRIMARY KEY (id)
    );
